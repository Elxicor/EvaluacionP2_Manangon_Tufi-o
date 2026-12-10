
CREATE TABLE public.categories (
    id uuid NOT NULL,
    codigo character varying(50) NOT NULL,
    nombre character varying(150) NOT NULL,
    descripcion text,
    estado boolean NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_eliminacion timestamp with time zone
);

CREATE TABLE public.product_categories (
    id uuid NOT NULL,
    product_id uuid NOT NULL,
    category_id uuid NOT NULL,
    estado boolean NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL
);

CREATE TABLE public.products (
    id uuid NOT NULL,
    sku character varying(50) NOT NULL,
    nombre character varying(150) NOT NULL,
    descripcion text,
    marca character varying(100),
    precio_venta numeric(10,2) NOT NULL,
    stock integer NOT NULL,
    stock_minimo integer NOT NULL,
    estado boolean NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_eliminacion timestamp with time zone,
    CONSTRAINT chk_product_precio_venta CHECK ((precio_venta >= (0)::numeric)),
    CONSTRAINT chk_product_stock CHECK ((stock >= 0)),
    CONSTRAINT chk_product_stock_minimo CHECK ((stock_minimo >= 0))
);

ALTER TABLE ONLY public.categories
    ADD CONSTRAINT categories_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.product_categories
    ADD CONSTRAINT product_categories_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.products
    ADD CONSTRAINT products_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.product_categories
    ADD CONSTRAINT uq_product_category UNIQUE (product_id, category_id);

CREATE UNIQUE INDEX ix_categories_codigo ON public.categories USING btree (codigo);

CREATE INDEX ix_product_categories_category_id ON public.product_categories USING btree (category_id);

CREATE INDEX ix_product_categories_product_id ON public.product_categories USING btree (product_id);

CREATE UNIQUE INDEX ix_products_sku ON public.products USING btree (sku);

ALTER TABLE ONLY public.product_categories
    ADD CONSTRAINT product_categories_category_id_fkey FOREIGN KEY (category_id) REFERENCES public.categories(id) ON DELETE CASCADE;

ALTER TABLE ONLY public.product_categories
    ADD CONSTRAINT product_categories_product_id_fkey FOREIGN KEY (product_id) REFERENCES public.products(id) ON DELETE CASCADE;

