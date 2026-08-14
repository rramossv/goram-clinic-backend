# GoRam Clinic — Plan Técnico Completo
### Sistema multi-clínica con suscripción mensual y facturación electrónica (El Salvador)
### Producto dentro de la marca GoRam

---

## 0. Cómo usar este documento

Esto es la especificación completa del sistema. La idea **no** es pegar todo este documento de una sola vez en Claude Code (VS Code) y pedirle "hazme todo" — para un sistema de este tamaño eso produce código genérico, inconsistente y difícil de depurar.

Lo que funciona mejor: le pegas este documento a Claude Code como **contexto del proyecto** (guárdalo como `CLAUDE.md` en la raíz del repo), y luego le vas pidiendo **una fase a la vez** (sección 12), revisando y probando lo que construye antes de pasar a la siguiente. Así Claude Code mantiene el contexto completo del sistema pero construye en incrementos que sí puedes verificar.

---

## 1. Qué es el sistema (modelo de negocio)

Una plataforma SaaS donde clínicas/doctores independientes se registran, pagan una suscripción mensual, y obtienen su propio espacio (tenant) para gestionar pacientes, citas, consultas y facturación. Hay planes diferenciados — algunos incluyen facturación electrónica (DTE) integrada con el Ministerio de Hacienda, otros no.

Dos "clientes" distintos a diseñar:
- **Tú (dueño del SaaS):** cobras la suscripción mensual a cada clínica, necesitas un panel de super-admin.
- **La clínica/doctor (tu cliente):** usa el sistema día a día para atender pacientes, y factura a *sus propios* pacientes.

---

## 2. Módulos que debe llevar el sistema (funcionalidad completa)

### 2.1 Sitio público / marketing
- Landing page, precios de planes, registro de nueva clínica (signup).
- Checkout de suscripción (selección de plan + pago).

### 2.2 Panel Super-Admin (tú, dueño del SaaS)
- Gestión de clínicas registradas (activar, suspender, ver uso).
- Gestión de planes y precios.
- Métricas: MRR, churn, clínicas activas, uso por clínica.
- Soporte / tickets básicos.
- Facturación de las suscripciones (a las clínicas).

### 2.3 Panel de la Clínica (multi-usuario, con roles)
- **Pacientes:** alta, historial, datos de contacto, alergias/antecedentes básicos.
- **Agenda / Citas:** calendario por doctor, disponibilidad, recordatorios (email/SMS/WhatsApp).
- **Consultas médicas:** notas de la consulta, diagnóstico, receta, adjuntar archivos (resultados de laboratorio, etc.).
- **Facturación a pacientes:** generar factura o Comprobante de Crédito Fiscal, con o sin DTE según el plan.
- **Inventario** (opcional, si la clínica vende insumos/medicamentos).
- **Reportes:** ingresos, citas atendidas, pacientes nuevos.
- **Gestión de personal:** doctores, recepcionistas, administradores de la clínica — con roles y permisos distintos.
- **Configuración fiscal de la clínica:** NIT, NRC, giro, establecimiento (necesario para DTE).

### 2.4 Portal del paciente (fase 2, opcional pero da mucho impacto visual)
- Ver sus próximas citas, historial, descargar sus facturas.

### 2.5 Transversal a todo el sistema
- Autenticación y roles (super-admin, admin de clínica, doctor, recepcionista, paciente).
- Notificaciones (email, y opcionalmente SMS/WhatsApp).
- Auditoría (quién hizo qué y cuándo — importante porque hay datos de salud).
- Backups automáticos.
- Multi-idioma no es necesario si es solo El Salvador, pero déjalo desacoplado por si acaso.

---

## 3. Arquitectura y stack recomendado

Mi recomendación, pensando en que esto maneja dinero, datos de salud, y que lo vas a construir vos (o un equipo pequeño) manteniéndolo en el tiempo:

| Capa | Recomendación | Por qué |
|---|---|---|
| Backend | **Java 21 + Spring Boot 3** | Ecosistema maduro para seguridad (Spring Security), transacciones financieras, tareas programadas (cobros mensuales), y librerías de firma digital robustas (necesarias para el DTE, que usa JWS/RS512). Además es el mismo stack que ya estás usando en IntelliJ, así que no partís de cero. |
| Frontend | **React + TypeScript + Vite + TailwindCSS + shadcn/ui** | Es el combo más usado hoy para paneles SaaS "que se vean impresionantes" sin reinventar componentes — shadcn/ui te da UI pulida (dashboards, tablas, calendarios) desde el día uno. |
| Base de datos | **PostgreSQL 16** | Soporta Row-Level Security (clave para aislar datos entre clínicas), JSON nativo (útil para guardar los DTE tal cual los devuelve Hacienda), y es gratuito. |
| Cache / colas | **Redis** (cache, sesiones) + **RabbitMQ** o **Spring Batch/Quartz** (para reintentos de transmisión de DTE y cobros recurrentes) | La transmisión a Hacienda puede fallar por red — necesitas colas con reintento, no llamadas síncronas directas desde el request del usuario. |
| Autenticación | **Spring Security + JWT**, resolviendo el tenant (clínica) por subdominio (`clinica1.tuapp.com`) o por token | Estándar y probado. |
| Almacenamiento de archivos | **S3-compatible** (AWS S3 o DigitalOcean Spaces, más barato) | Para PDFs de DTE, adjuntos de expedientes. |
| Infraestructura | **Docker** + un VPS/PaaS (Railway, Render, o DigitalOcean si querés más control) | No necesitas Kubernetes para el MVP; eso es sobre-ingeniería al inicio. |
| Migraciones DB | **Flyway** | Versiona tu esquema junto con el código. |

**Nota sobre multi-tenancy:** con este volumen (clínicas pequeñas), te recomiendo **un solo esquema de base de datos compartido**, con una columna `tenant_id` (= id de la clínica) en cada tabla relevante, reforzada con **Row-Level Security de PostgreSQL** (no solo un `WHERE tenant_id = ?` en el código — eso se te puede olvidar en un query y filtrar datos entre clínicas). Es más barato de operar que "una base de datos por clínica" y sigue siendo seguro si la RLS está bien puesta.

---

## 4. Modelo de datos (entidades principales)

```
Tenant (Clinica)
  ├── id, nombre, NIT, NRC, giro, plan_id, estado, fecha_registro

Establecimiento (para DTE)
  ├── tenant_id, codigo_establecimiento_MH, tipo_establecimiento, direccion

Usuario
  ├── id, tenant_id (null si es super-admin), nombre, email, password_hash, rol

Rol: SUPER_ADMIN | ADMIN_CLINICA | DOCTOR | RECEPCIONISTA | PACIENTE

Paciente
  ├── id, tenant_id, nombre, dui/nit, fecha_nacimiento, contacto, alergias

Cita
  ├── id, tenant_id, paciente_id, doctor_id, fecha_hora, estado, motivo

Consulta
  ├── id, cita_id, notas, diagnostico, receta, adjuntos[]

Plan
  ├── id, nombre, precio_mensual, incluye_facturacion_electronica (bool), limites (num_usuarios, num_pacientes)

Suscripcion
  ├── id, tenant_id, plan_id, estado, fecha_inicio, proxima_fecha_cobro

Factura (a pacientes)
  ├── id, tenant_id, paciente_id, items[], subtotal, iva, total, tipo_dte, estado

DocumentoTributarioElectronico (DTE)
  ├── id, factura_id, codigo_generacion (UUID), numero_control, sello_recepcion,
  │   json_enviado, json_respuesta_hacienda, estado (PENDIENTE/ACEPTADO/RECHAZADO), ambiente

Pago (cobro de la suscripción SaaS)
  ├── id, tenant_id, suscripcion_id, monto, metodo, estado, referencia_pasarela

Auditoria
  ├── id, tenant_id, usuario_id, accion, entidad, entidad_id, timestamp
```

---

## 5. Planes de suscripción (ejemplo)

| Plan | Incluye |
|---|---|
| Básico | Pacientes + Agenda + Consultas. Facturación simple **sin** DTE (factura interna, no válida ante Hacienda). |
| Profesional | Todo lo anterior + **Facturación Electrónica DTE** integrada + reportes financieros. |
| Clínica (multi-doctor) | Todo lo anterior + múltiples doctores/usuarios + portal del paciente + soporte prioritario. |

El campo clave en tu tabla `Plan` es `incluye_facturacion_electronica` — controla si el módulo de DTE aparece habilitado para esa clínica.

---

## 6. Facturación Electrónica DTE — El Salvador (Ministerio de Hacienda)

Esto es lo más delicado técnicamente, así que va aparte. Basado en la documentación oficial y guías de integración vigentes:

**Documentos tributarios (11 tipos)** — los que más vas a usar en una clínica:
- **FE (código 01):** Factura Electrónica, venta a consumidor final.
- **CCFE (código 03):** Comprobante de Crédito Fiscal, para clientes con NRC (empresas).
- **NCE/NDE (códigos 05/06):** Notas de crédito/débito, para anulaciones o ajustes.

**Flujo técnico:**
1. Se genera el documento en tu sistema con los datos de la consulta/paciente.
2. Se construye el **JSON** según el esquema oficial de la DGII (cada tipo de documento tiene su propio esquema, y se actualizan periódicamente — hay que vigilar el catálogo oficial).
3. Se **firma digitalmente** con JWS (JSON Web Signature) usando **RS512**, con un certificado RSA emitido específicamente por la DGII (no sirve un certificado comercial cualquiera).
4. Se **transmite** vía API REST:
   - Pruebas: `apitest.dtes.mh.gob.sv` (ambiente `"00"`)
   - Producción: `api.dtes.mh.gob.sv` (ambiente `"01"`)
   - El token de autenticación se obtiene en `admin.factura.gob.sv`.
5. Hacienda responde con un **Sello de Recepción** (aceptado) o rechazo con motivo.
6. Se entrega el PDF/JSON al paciente y se almacena (mínimo 10 años).

**Requisitos previos (no técnicos, pero bloqueantes):**
- La clínica necesita **NIT y NRC activos**.
- Cada establecimiento debe estar **registrado oficialmente ante Hacienda** (Formulario F-210) — un DTE con un código de establecimiento no registrado se rechaza automáticamente.
- Se necesita el **certificado de firma digital** emitido por Hacienda (trámite que hace la clínica, no vos como desarrollador).
- Antes de producción, Hacienda pide enviar **al menos 10 documentos de prueba de cada tipo** en el ambiente de pruebas.

**Decisión importante de arquitectura — dos caminos:**

1. **Integración directa con Hacienda** (construir tu propio firmador/transmisor). Te da control total, pero implica mantener el esquema JSON actualizado, manejar la firma RS512, contingencias offline, reintentos, etc. Es trabajo considerable y "vive" como un microservicio aparte (`servicio-dte`) para no acoplarlo al resto del sistema.

2. **Usar un proveedor certificado ya existente como intermediario** (ej. Facxi, Softland, EJJE/Digifact, Gosocket, EDICOM — todos operan en El Salvador) que expone una API simple donde vos les mandas los datos de la venta y ellos hacen la firma + transmisión + cumplimiento del catálogo actualizado.

**Mi recomendación para el MVP: opción 2.** Te ahorra semanas de trabajo y de mantenimiento continuo (cada cambio normativo de Hacienda te lo resuelve el proveedor). Podés migrar a integración directa más adelante si el volumen lo justifica. De cualquier forma, diseña tu módulo de facturación con una **interfaz/abstracción** (`EmisorDTE`) para que el resto del sistema no dependa de si emitís directo o via proveedor.

**Validación clave:** el IVA (13%) se calcula sobre el monto **antes de impuesto**, no incluido — es un error común.

---

## 7. Cobro de las suscripciones (tu ingreso como dueño del SaaS)

Esto es un problema aparte de la facturación a pacientes: es el cobro **mensual recurrente que las clínicas te pagan a vos**.

Importante: **Stripe no confirma soporte como comerciante radicado en El Salvador** (su cobertura de países mercantes es limitada en Centroamérica), así que no lo des por hecho como tu pasarela principal. Opciones locales con soporte de tarjetas:

- **Wompi (Banco Agrícola):** pagos con tarjeta, liquidación directa a cuenta en Banco Agrícola.
- **Pagadito:** acepta tarjetas internacionales, botones de pago fáciles de integrar.
- Proveedores tipo **Merchant of Record** (ej. 4Geeks Payments) que sí están orientados a modelos de suscripción/recurrencia y manejan la parte de cumplimiento fiscal internacional por vos.

Para el MVP, lo más simple: cobro con Wompi o Pagadito + reconciliación manual/automática de estado de la suscripción, con un job programado (Spring Batch/Quartz) que revisa suscripciones vencidas y suspende acceso si no hay pago.

---

## 8. Seguridad y cumplimiento

- **Aislamiento entre clínicas:** Row-Level Security en PostgreSQL, nunca confiar solo en filtros de aplicación.
- **Cifrado:** TLS en todo el tráfico; cifrado en reposo para campos sensibles de pacientes.
- **Control de acceso:** roles estrictos — una recepcionista no debería ver notas clínicas completas, por ejemplo.
- **Auditoría:** registrar quién accedió/modificó cada expediente (obligatorio en cualquier sistema de salud serio).
- **Ley de Protección de Datos Personales (LPDP) de El Salvador:** es relativamente nueva — dado que vas a manejar datos de salud (categoría sensible), conviene revisar sus requisitos vigentes de consentimiento y tratamiento de datos antes de lanzar (te dejo la fuente abajo).
- **Backups:** automáticos y probados (un backup que nunca restauraste no es un backup).

---

## 9. Infraestructura / despliegue

- Contenerizar backend y frontend con **Docker** (`docker-compose` para desarrollo local: app + Postgres + Redis).
- Empezar en un solo VPS o PaaS (Railway/Render/DigitalOcean) — no necesitas arquitectura de microservicios distribuida para el MVP, excepto el servicio de DTE que sí conviene aislar por sus reintentos/colas.
- CI/CD simple con GitHub Actions: build + tests + deploy.
- Monitoreo básico (logs centralizados, alertas si falla la transmisión de un DTE).

---

## 10. Roadmap por fases (para no intentar construir todo de una vez)

**Fase 1 — Núcleo multi-tenant (2-3 semanas):**
Registro de clínicas, autenticación con roles, aislamiento por tenant, panel super-admin básico.

**Fase 2 — Operación clínica (2-3 semanas):**
Pacientes, agenda/citas, consultas médicas.

**Fase 3 — Suscripciones y cobro (1-2 semanas):**
Planes, integración con pasarela de pago local, suspensión automática por falta de pago.

**Fase 4 — Facturación electrónica (2-4 semanas):**
Integración con proveedor DTE (o directa con Hacienda), emisión de facturas a pacientes, notas de crédito.

**Fase 5 — Pulido (1-2 semanas):**
Portal del paciente, reportes, notificaciones, UI final "impresionante".

---

## 11. Cómo ejecutarlo con Claude Code en VS Code

Guarda este documento como `CLAUDE.md` en la raíz de tu repo (Claude Code lo lee automáticamente como contexto del proyecto). Luego, pídele **una fase a la vez**, por ejemplo:

```
Lee CLAUDE.md para el contexto completo del sistema.
Este proyecto se llama GoRam Clinic (producto de la marca GoRam).
Vamos a construir la Fase 1: núcleo multi-tenant.
Necesito:
1. Proyecto Spring Boot 3 (Java 21) con Spring Web, Spring Security, Spring Data JPA, PostgreSQL, Flyway.
2. Entidades: Tenant, Usuario (con rol), Establecimiento.
3. Registro de una nueva clínica (endpoint + migración Flyway).
4. Autenticación JWT con resolución de tenant.
5. Row-Level Security en PostgreSQL para aislar datos por tenant_id.
Ve creando el proyecto paso a paso, explicando cada decisión, y detente después de cada componente para que yo lo pruebe antes de seguir.
```

Cuando esa fase esté probada y funcionando, avanza a la Fase 2 con el mismo patrón. Esto te da control real sobre lo que se construye, en vez de recibir 10,000 líneas de código de golpe que no sabés si funcionan.

---

## Fuentes consultadas

- [Guía Completa de Facturación Electrónica en El Salvador (2026) — Facxi](https://facxi.com/blog/guia-facturacion-electronica-el-salvador)
- [DTE El Salvador: Guía de Factura Electrónica y 11 Documentos Tributarios — ivacalculator](https://ivacalculator.com/el-salvador/dte-factura-electronica/)
- [Guía de Integración Factura Electrónica SV — Ministerio de Hacienda (PDF oficial)](https://factura.gob.sv/wp-content/uploads/2021/11/FESVDGIIMH_GuiaIntegracionFacturaElectronicasSV.pdf)
- [Actualización DTE El Salvador: cambios obligatorios para 2026 — LLB Solutions](https://llbsolutions.com/es/actualizacion-dte-el-salvador-2026/)
- [Pasarelas de Pago en El Salvador: Guía y Opciones — 4Geeks](https://blog.4geeks.io/es/el-salvador-las-mejores-pasarelas-de-pago-locales/)
- [Stripe global availability](https://stripe.com/global)
- [Privacidad en la Era Digital: Ley de Protección de Datos en El Salvador — LatinAlliance](https://latinalliance.co/2026/03/27/proteccion-datos-personales-el-salvador-lpdp-guia/)
