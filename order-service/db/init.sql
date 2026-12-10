-- Esquema de order_db y permisos minimos. MySQL lo ejecuta una sola vez, con el volumen vacio.
CREATE TABLE orders (
  id BINARY(16) NOT NULL,
  user_id BINARY(16) NOT NULL,
  status ENUM('CANCELLED','COMPLETED','CONFIRMED','PENDING') NOT NULL,
  observations VARCHAR(500) DEFAULT NULL,
  total DECIMAL(12,2) NOT NULL,
  updated_by BINARY(16) DEFAULT NULL,
  version INT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  deleted_at DATETIME(6) DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_orders_user (user_id),
  KEY idx_orders_status (status),
  CONSTRAINT chk_orders_total CHECK (total >= 0)
) ENGINE=InnoDB;

CREATE TABLE order_items (
  id BINARY(16) NOT NULL,
  order_id BINARY(16) NOT NULL,
  product_id BINARY(16) NOT NULL,
  product_name VARCHAR(150) NOT NULL,
  product_sku VARCHAR(50) NOT NULL,
  unit_price DECIMAL(12,2) NOT NULL,
  quantity INT NOT NULL,
  subtotal DECIMAL(12,2) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_order_items_product (order_id, product_id),
  CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders (id),
  CONSTRAINT chk_order_items_price CHECK (unit_price > 0 AND unit_price <= 1000000),
  CONSTRAINT chk_order_items_quantity CHECK (quantity BETWEEN 1 AND 100),
  CONSTRAINT chk_order_items_subtotal CHECK (subtotal = unit_price * quantity)
) ENGINE=InnoDB;

-- Auditoria de solo insercion, escrita en la misma transaccion que el cambio que describe.
CREATE TABLE audit_log (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  action VARCHAR(30) NOT NULL,
  order_id BINARY(16) NOT NULL,
  actor_id BINARY(16) NOT NULL,
  detail VARCHAR(100) DEFAULT NULL,
  request_id VARCHAR(64) DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_audit_order (order_id)
) ENGINE=InnoDB;

-- Una fila por cliente: serializa sus creaciones para que el limite de pendientes no se salte.
CREATE TABLE order_locks (
  user_id BINARY(16) NOT NULL,
  PRIMARY KEY (user_id)
) ENGINE=InnoDB;

-- La imagen de MySQL concede ALL sobre la base a MYSQL_USER: se retira y se concede tabla por tabla.
-- Sin DELETE (la eliminacion es logica), sin permisos de estructura y la auditoria no se puede alterar.
REVOKE ALL PRIVILEGES ON `order\_db`.* FROM 'order_app'@'%';
GRANT SELECT, INSERT, UPDATE ON order_db.orders TO 'order_app'@'%';
GRANT SELECT, INSERT, UPDATE ON order_db.order_items TO 'order_app'@'%';
GRANT SELECT, INSERT, UPDATE ON order_db.order_locks TO 'order_app'@'%';
GRANT SELECT, INSERT ON order_db.audit_log TO 'order_app'@'%';
