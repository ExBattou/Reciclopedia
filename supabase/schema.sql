-- =============================================================================
-- Reciclopedia UADE — Esquema base (CLD-02)
-- Destino en el repo: supabase/schema.sql
-- Ejecutar en: Supabase Dashboard > SQL Editor > New query > pegar > Run
-- Idempotente: se puede volver a ejecutar sin romper nada.
-- =============================================================================


-- -----------------------------------------------------------------------------
-- 1. Catálogo de facultades
-- -----------------------------------------------------------------------------
create table if not exists public.faculties (
    code        text primary key,
    name        text not null,
    created_at  timestamptz not null default now()
);

comment on table public.faculties is
    'Facultades de UADE que compiten en el ranking de reciclaje.';

-- ⚠️  Los CÓDIGOS salen del ticket CLD-02 y son correctos.
--     Los NOMBRES marcados con (?) no los pude verificar en fuentes oficiales:
--     confirmarlos con el docente antes de dar la tarea por cerrada.
insert into public.faculties (code, name) values
    ('FACE', 'Facultad de Ciencias Económicas'),
    ('FAIN', 'Facultad de Ingeniería y Ciencias Exactas'),
    ('FADI', 'Facultad de Arquitectura y Diseño'),          -- (?) confirmar
    ('FARU', 'Facultad de Arquitectura y Urbanismo'),       -- (?) confirmar
    ('FAJU', 'Facultad de Ciencias Jurídicas y Sociales'),
    ('FAEN', 'Facultad de Estudios en Negocios'),           -- (?) confirmar
    ('FASA', 'Facultad de Ciencias de la Salud')            -- (?) confirmar
on conflict (code) do nothing;


-- -----------------------------------------------------------------------------
-- 2. Escaneos
--    El id lo genera el cliente (RecyclabilityAssessment.scanId es un Uuid).
--    Mandarlo desde la app permite reintentos idempotentes: si la cola offline
--    reenvía un escaneo ya subido, el insert choca con la PK y no duplica puntos.
-- -----------------------------------------------------------------------------
create table if not exists public.waste_scans (
    id                uuid primary key default gen_random_uuid(),
    faculty_code      text not null
                      references public.faculties(code) on update cascade,
    primary_material  text not null,
    traffic_light     text not null
                      check (traffic_light in ('GREEN', 'YELLOW', 'RED')),
    target_bin        text
                      check (target_bin in ('RECYCLABLES_GREEN',
                                            'RESIDUALS_BLACK',
                                            'BOTTLE_CAP_CAMPAIGN',
                                            'SPECIAL_E_WASTE')),
    confidence_score  real not null
                      check (confidence_score >= 0 and confidence_score <= 1),
    co2_saved_grams   numeric(10,2) not null default 0
                      check (co2_saved_grams >= 0),
    points_earned     integer not null default 0
                      check (points_earned >= 0 and points_earned <= 1000),
    inference_source  text not null default 'EDGE_TFLITE'
                      check (inference_source in ('EDGE_TFLITE',
                                                  'CLOUD_GEMINI_VLM',
                                                  'CLOUD_OPENAI_VLM',
                                                  'EDGE_DEGRADED_FALLBACK')),
    image_path        text,
    created_at        timestamptz not null default now()
);

comment on table public.waste_scans is
    'Un registro por escaneo. Append-only: no se actualiza ni se borra desde la app.';
comment on column public.waste_scans.image_path is
    'Ruta del objeto dentro del bucket scan-images. Null si el usuario no subió la foto.';

create index if not exists idx_waste_scans_faculty
    on public.waste_scans (faculty_code);
create index if not exists idx_waste_scans_created_at
    on public.waste_scans (created_at desc);


-- -----------------------------------------------------------------------------
-- 3. Vistas de ranking e impacto
--    security_invoker = true hace que la vista respete el RLS de quien consulta
--    (Postgres 15+). Sin esto la vista correría con permisos del creador y
--    Supabase la marcaría como "security definer view" en su linter.
-- -----------------------------------------------------------------------------
create or replace view public.v_faculty_leaderboard
with (security_invoker = true) as
select
    f.code                                  as faculty_code,
    f.name                                  as faculty_name,
    count(s.id)                             as total_scans,
    coalesce(sum(s.points_earned), 0)       as total_points,
    coalesce(sum(s.co2_saved_grams), 0)     as total_co2_saved_grams,
    rank() over (
        order by coalesce(sum(s.points_earned), 0) desc
    )                                       as position
from public.faculties f
left join public.waste_scans s on s.faculty_code = f.code
group by f.code, f.name;

comment on view public.v_faculty_leaderboard is
    'Ranking entre facultades. Incluye las que todavía no tienen escaneos (left join).';


create or replace view public.v_campus_impact
with (security_invoker = true) as
select
    count(*)                                             as total_scans,
    count(distinct faculty_code)                         as participating_faculties,
    coalesce(sum(points_earned), 0)                      as total_points,
    coalesce(sum(co2_saved_grams), 0)                    as total_co2_saved_grams,
    round(coalesce(sum(co2_saved_grams), 0) / 1000, 2)   as total_co2_saved_kg,
    count(*) filter (where traffic_light = 'GREEN')      as recyclable_scans,
    count(*) filter (where traffic_light = 'RED')        as non_recyclable_scans,
    max(created_at)                                      as last_scan_at
from public.waste_scans;

comment on view public.v_campus_impact is
    'Totales agregados de todo el campus, para la pantalla de impacto ambiental.';


-- -----------------------------------------------------------------------------
-- 4. Row Level Security
--    La app lleva la publishable key embebida, así que cualquiera puede
--    descompilar el APK y llamar a la API. RLS es lo único que la contiene.
-- -----------------------------------------------------------------------------
alter table public.faculties   enable row level security;
alter table public.waste_scans enable row level security;

-- Catálogo: lectura para todos, escritura sólo desde el backend (secret key).
drop policy if exists faculties_select_public on public.faculties;
create policy faculties_select_public
    on public.faculties
    for select
    to anon, authenticated
    using (true);

-- Escaneos: cualquiera registra, cualquiera lee (no hay datos personales).
drop policy if exists waste_scans_insert_public on public.waste_scans;
create policy waste_scans_insert_public
    on public.waste_scans
    for insert
    to anon, authenticated
    with check (true);

drop policy if exists waste_scans_select_public on public.waste_scans;
create policy waste_scans_select_public
    on public.waste_scans
    for select
    to anon, authenticated
    using (true);

-- Sin políticas de UPDATE ni DELETE: con la publishable key la tabla es
-- append-only. Nadie puede editar ni borrar escaneos ajenos.


-- -----------------------------------------------------------------------------
-- 5. Storage: bucket de imágenes
-- -----------------------------------------------------------------------------
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
    'scan-images',
    'scan-images',
    false,                                              -- privado: se lee con signed URLs
    5242880,                                            -- 5 MB por archivo
    array['image/jpeg', 'image/png', 'image/webp']
)
on conflict (id) do nothing;

-- storage.objects ya viene con RLS habilitado por Supabase.
drop policy if exists scan_images_insert on storage.objects;
create policy scan_images_insert
    on storage.objects
    for insert
    to anon, authenticated
    with check (bucket_id = 'scan-images');

-- Sin política de SELECT: las imágenes no se listan ni se descargan con la
-- publishable key. Para leerlas hay que generar signed URLs desde el backend.


-- -----------------------------------------------------------------------------
-- 6. Permisos a nivel de rol (GRANT)
--    Ojo: RLS y GRANT son capas distintas y hacen falta las dos.
--      - GRANT decide si el rol puede tocar la tabla.
--      - La politica RLS decide que filas ve dentro de ella.
--    Sin estos grants, PostgREST responde 401 / 42501 aunque las politicas
--    esten perfectas. Supabase los agrega solo nada mas si el proyecto tiene
--    activado "Grant API access to new tables automatically"; dejarlos escritos
--    aca hace que el esquema funcione igual en cualquier proyecto.
-- -----------------------------------------------------------------------------
grant usage on schema public to anon, authenticated;

grant select on public.faculties             to anon, authenticated;
grant select on public.v_faculty_leaderboard to anon, authenticated;
grant select on public.v_campus_impact       to anon, authenticated;

-- Append-only tambien a nivel de privilegios: ni update ni delete.
grant select, insert on public.waste_scans   to anon, authenticated;
