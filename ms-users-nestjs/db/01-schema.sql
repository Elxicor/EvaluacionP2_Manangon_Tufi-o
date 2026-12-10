
CREATE EXTENSION IF NOT EXISTS "uuid-ossp" WITH SCHEMA public;

COMMENT ON EXTENSION "uuid-ossp" IS 'generate universally unique identifiers (UUIDs)';

CREATE TABLE public.auth_challenges (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    kind character varying(20) NOT NULL,
    payload jsonb NOT NULL,
    "expiresAt" timestamp with time zone NOT NULL,
    attempts integer DEFAULT 5 NOT NULL
);

CREATE TABLE public.menus (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    modulo_id uuid NOT NULL,
    padre_id uuid,
    label character varying(100) NOT NULL,
    icon character varying(100),
    url character varying(255),
    orden integer DEFAULT 0 NOT NULL,
    estado boolean DEFAULT true NOT NULL
);

CREATE TABLE public.modulos (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    codigo character varying(50) NOT NULL,
    nombre character varying(100) NOT NULL,
    descripcion character varying(255),
    imagen_url character varying(1000),
    estado boolean DEFAULT true NOT NULL,
    version integer NOT NULL,
    fecha_creacion timestamp without time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp without time zone DEFAULT now() NOT NULL,
    fecha_eliminacion timestamp without time zone
);

CREATE TABLE public.role_modulos (
    role_id uuid NOT NULL,
    modulo_id uuid NOT NULL,
    estado boolean DEFAULT true NOT NULL,
    fecha_asignacion timestamp without time zone DEFAULT now() NOT NULL
);

CREATE TABLE public.roles (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    rol character varying(50) NOT NULL,
    estado boolean DEFAULT true NOT NULL,
    imagen_url text,
    version integer NOT NULL,
    fecha_creacion timestamp without time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp without time zone DEFAULT now() NOT NULL,
    fecha_eliminacion timestamp without time zone
);

CREATE TABLE public.user_email_notices (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    email character varying(150) NOT NULL,
    event character varying(120) NOT NULL,
    "nextAttempt" timestamp with time zone NOT NULL,
    attempts integer DEFAULT 0 NOT NULL
);

CREATE TABLE public.user_roles (
    user_id uuid NOT NULL,
    role_id uuid NOT NULL,
    fecha_asignacion timestamp without time zone DEFAULT now() NOT NULL,
    estado boolean DEFAULT true NOT NULL,
    version integer NOT NULL,
    fecha_actualizacion timestamp without time zone DEFAULT now() NOT NULL
);

CREATE TABLE public.users (
    id uuid DEFAULT public.uuid_generate_v4() NOT NULL,
    cedula character varying(10) NOT NULL,
    nombres character varying(100) NOT NULL,
    apellidos character varying(100) NOT NULL,
    fecha_nacimiento date NOT NULL,
    username character varying(50) NOT NULL,
    email character varying(150) NOT NULL,
    telefono character varying(10) NOT NULL,
    avatar text,
    google_sub character varying(255),
    password character varying(255) NOT NULL,
    estado boolean DEFAULT true NOT NULL,
    token_version integer DEFAULT 0 NOT NULL,
    demo_seed_account boolean DEFAULT false NOT NULL,
    version integer NOT NULL,
    fecha_creacion timestamp without time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp without time zone DEFAULT now() NOT NULL,
    fecha_eliminacion timestamp without time zone,
    CONSTRAINT "CHK_users_cedula" CHECK (((cedula)::text ~ '^[0-9]{10}$'::text)),
    CONSTRAINT "CHK_users_telefono" CHECK (((telefono)::text ~ '^[0-9]{10}$'::text))
);

ALTER TABLE ONLY public.user_roles
    ADD CONSTRAINT "PK_23ed6f04fe43066df08379fd034" PRIMARY KEY (user_id, role_id);

ALTER TABLE ONLY public.menus
    ADD CONSTRAINT "PK_3fec3d93327f4538e0cbd4349c4" PRIMARY KEY (id);

ALTER TABLE ONLY public.user_email_notices
    ADD CONSTRAINT "PK_53445f6aef6f605f3e203178fd6" PRIMARY KEY (id);

ALTER TABLE ONLY public.auth_challenges
    ADD CONSTRAINT "PK_6993bc9c45bbf5948e4118de560" PRIMARY KEY (id);

ALTER TABLE ONLY public.users
    ADD CONSTRAINT "PK_a3ffb1c0c8416b9fc6f907b7433" PRIMARY KEY (id);

ALTER TABLE ONLY public.modulos
    ADD CONSTRAINT "PK_ba8d97b7acc232a928b1d686c5f" PRIMARY KEY (id);

ALTER TABLE ONLY public.role_modulos
    ADD CONSTRAINT "PK_babb84fdbc63a3a2eb66a73e84b" PRIMARY KEY (role_id, modulo_id);

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT "PK_c1433d71a4838793a49dcad46ab" PRIMARY KEY (id);

ALTER TABLE ONLY public.users
    ADD CONSTRAINT "UQ_68b61ba0fb359b93b517cf1073d" UNIQUE (google_sub);

CREATE INDEX "IDX_21bff658ed40bc3bfac4295615" ON public.user_email_notices USING btree ("nextAttempt");

CREATE INDEX "IDX_8bf683b830811e77a58613f346" ON public.auth_challenges USING btree ("expiresAt");

CREATE INDEX "IDX_menus_modulo_padre" ON public.menus USING btree (modulo_id, padre_id);

CREATE INDEX "IDX_role_modulos_modulo" ON public.role_modulos USING btree (modulo_id);

CREATE INDEX "IDX_user_roles_role" ON public.user_roles USING btree (role_id);

CREATE INDEX "IDX_user_roles_user" ON public.user_roles USING btree (user_id);

CREATE UNIQUE INDEX "UQ_modulos_codigo" ON public.modulos USING btree (codigo);

CREATE UNIQUE INDEX "UQ_roles_rol" ON public.roles USING btree (rol);

CREATE UNIQUE INDEX "UQ_users_cedula" ON public.users USING btree (cedula);

CREATE UNIQUE INDEX "UQ_users_email" ON public.users USING btree (email);

CREATE UNIQUE INDEX "UQ_users_telefono" ON public.users USING btree (telefono);

CREATE UNIQUE INDEX "UQ_users_username" ON public.users USING btree (username);

ALTER TABLE ONLY public.role_modulos
    ADD CONSTRAINT "FK_64fc8a96c09c0ec781ae1d23eab" FOREIGN KEY (modulo_id) REFERENCES public.modulos(id) ON DELETE CASCADE;

ALTER TABLE ONLY public.role_modulos
    ADD CONSTRAINT "FK_66d9926c45f732abb78be0d7aed" FOREIGN KEY (role_id) REFERENCES public.roles(id) ON DELETE CASCADE;

ALTER TABLE ONLY public.user_roles
    ADD CONSTRAINT "FK_87b8888186ca9769c960e926870" FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;

ALTER TABLE ONLY public.user_roles
    ADD CONSTRAINT "FK_b23c65e50a758245a33ee35fda1" FOREIGN KEY (role_id) REFERENCES public.roles(id) ON DELETE CASCADE;

ALTER TABLE ONLY public.menus
    ADD CONSTRAINT "FK_c98ef094155594a7a07eee0f7b8" FOREIGN KEY (padre_id) REFERENCES public.menus(id) ON DELETE RESTRICT;

ALTER TABLE ONLY public.menus
    ADD CONSTRAINT "FK_ec92c7e27c3bd9e4837b7509153" FOREIGN KEY (modulo_id) REFERENCES public.modulos(id) ON DELETE CASCADE;

