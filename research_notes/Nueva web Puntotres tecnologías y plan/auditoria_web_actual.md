# Auditoría de la web actual de Punto Tres (puntotres.es / puntotres.com), diciembre 2026

> **AVISO DE ALCANCE, LEER PRIMERO.** Esta auditoría **no pudo leer la web en vivo**. El proxy de red de esta sesión rechaza `www.puntotres.es`, `puntotres.es` y `www.puntotres.com` (HTTP 403 "no rule or network setting allows this host"), y la herramienta de fetch tampoco los resuelve. También fallaron las vías alternativas: `web.archive.org` (bloqueado por la herramienta), `builtwith.com` y `leatherbarcelona.com` (no resuelven en la sesión) y la API de PageSpeed Insights (HTTP 429).
>
> **Todo lo que sigue procede de resultados de un buscador web (títulos, URLs y fragmentos indexados, resumidos por la herramienta de búsqueda), consultados el 2026-12-15.** No se ha visto ni una línea de HTML, ni una cabecera HTTP, ni `robots.txt`, ni `sitemap.xml`, ni `/wp-json/`. Por tanto:
> - Las secciones de **tecnología, seguridad, rendimiento, SEO técnico y accesibilidad están sin verificar** y se dejan casi enteras como *Gaps*.
> - Los fragmentos del buscador no llevan fecha: una URL indexada puede no existir ya en diciembre de 2026.
> - Para completar la auditoría hay que **permitir `puntotres.es`, `www.puntotres.es`, `puntotres.com` y `www.puntotres.com` en los ajustes de red de la sesión** (y, opcionalmente, `web.archive.org` y `www.googleapis.com`), o ejecutar los comandos del final desde un PC con salida normal a Internet.

**Páginas leídas directamente: ninguna.**
**Páginas conocidas solo por fragmento del buscador:** `puntotres.es/inicio/`, `puntotres.com/en/home/`, `puntotres.com/en/about-us/`, `puntotres.com/en/know-how-en/`, `puntotres.com/en/contact/`, `puntotres.com/en/legal-notice/`, `puntotres.com/en/privacy-policy/`, `puntotres.com/en/cookie-policy/`, `puntotres.com/tienda/coleccion-aw-19-20/96500s-nat-mr/`, `www.puntotres.net/politica-de-privacidad/`.
**No alcanzadas por ninguna vía:** categorías, carrito, checkout, `robots.txt`, `sitemap.xml`, `/wp-json/`, `wp-login.php`, `xmlrpc.php`, cabeceras HTTP.

---

## 1. ¿Tienda real o web de marca? B2C, B2B o ambos, idiomas, monedas, y relación entre puntotres.es y puntotres.com

### Takeaway
Según lo indexado, **puntotres.es es una web corporativa B2B** ("diseñamos, fabricamos y distribuimos bolsos y accesorios de piel para marcas de moda"), no una tienda; el mensaje actual de **puntotres.com** es el mismo en inglés ("strategic partner in leather goods"). Sobrevive indexado al menos un resto de una **tienda B2C antigua en puntotres.com/tienda/** (colección AW 19-20, precios en euros con IVA), cuyo estado actual (activa, residual o huérfana) no se pudo comprobar.

### Cited Findings
- El buscador indexa `https://puntotres.es/inicio/` con título "Inicio" y el texto "Diseñamos, fabricamos y distribuimos bolsos y accesorios de piel para marcas de moda", mención a trabajar desde 1991 en Barcelona, un correo `@puntotres.com` y el teléfono +34 934 42 51 35 (fragmento del buscador, no lectura directa) — [puntotres.es/inicio](https://puntotres.es/inicio/)
- `https://puntotres.com/en/home/` aparece indexada con título "PuntoTres" y se presenta como "strategic partner in leather goods", con sede en Barcelona, que trabaja con marcas de lujo y premium y dice haber desarrollado más de 700 colecciones (dato autodeclarado, fragmento del buscador) — [puntotres.com/en/home](https://puntotres.com/en/home/)
- Existe una ruta en inglés con prefijo `/en/` en puntotres.com: `about-us`, `know-how-en`, `contact`, `legal-notice`, `privacy-policy`, `cookie-policy` — [About us](https://puntotres.com/en/about-us/), [Know-how](https://puntotres.com/en/know-how-en/), [Contact](https://puntotres.com/en/contact/), [Legal notice](https://puntotres.com/en/legal-notice/), [Privacy policy](https://puntotres.com/en/privacy-policy/), [Cookie policy](https://puntotres.com/en/cookie-policy/)
- La página Know-how describe un proceso B2B completo: reunión de briefing, prototipos, materiales, producción, control de calidad y logística; y dice trabajar solo con curtidurías certificadas por el Leather Working Group (fragmento del buscador) — [puntotres.com/en/know-how-en](https://puntotres.com/en/know-how-en/)
- La página de contacto dice que gestionan tanto producciones limitadas como colecciones a gran escala, y aplicaciones a medida (herrajes, grabados, packaging) (fragmento del buscador) — [puntotres.com/en/contact](https://puntotres.com/en/contact/)
- Sigue indexada una ficha de producto de tienda en puntotres.com: "96500S NAT-MR - Puntotres Barcelona", bajo `/tienda/coleccion-aw-19-20/`, categoría "Bolsos", bolso saco de piel grabada serpiente, 28 x 17 x 25 cm, exterior 100 % piel vacuno, 90,00 EUR (IVA incluido) rebajado desde 230,00 EUR (fragmento del buscador) — [puntotres.com ficha 96500S](https://puntotres.com/tienda/coleccion-aw-19-20/96500s-nat-mr/)
- Contacto publicado en la web: Carrer de la Indústria, 585, 08918 Badalona, Barcelona; +34 93 442 51 35; puntotres@puntotres.com (fragmento del buscador) — [puntotres.com/en/contact](https://puntotres.com/en/contact/)
- El objeto social registrado es B2B/mayorista: "el diseño, la fabricación, por sí misma o a través de terceros y la venta al mayor de cinturones, bolsos y otros artículos complementarios del vestir" — [Kompass](https://es.kompass.com/c/puntotres-bags-belts/es990008954579/)
- Contexto de marca propia: Leather Cluster Barcelona describe Puntotres como empresa catalana fundada en 1991 por Jordi Llavina y Sandra Pamias, con diseños para mujer y hombre, que además colabora con otras firmas en diseño, fabricación y distribución (fragmento del buscador; página no leída) — [Leather Cluster Barcelona](https://leatherbarcelona.com/es/puntotres-diseno-y-calidad-en-accesorios-de-piel/)
- La marca de consumo existió y circula en segunda mano: un anuncio de Vinted cita un precio original de 270 EUR; hay listados en Wallapop, Poshmark y Etsy ("Genuino PUNTOTRES España desde 1991") — [Vinted](https://www.vinted.es/items/800815176-bolso-de-piel-marron-marca-puntotres), [Etsy](https://www.etsy.com/es/listing/1557106492/genuino-puntotres-espana-desde-1991), [Poshmark](https://poshmark.com/browse/puntotres-handbags?department=Women&category=Bags&sort_by=relevance_v2&all_size=true)
- Existe un tercer dominio con nombre parecido, `puntotres.net`, con política de privacidad a nombre de "PUNTO TRES SL" y correo puntotres@puntotres.net — [puntotres.net](https://www.puntotres.net/politica-de-privacidad/)

### Inferences
- El encargo describía puntotres.es como "marca de bolsos, tienda". La evidencia indexada apunta a otra cosa: **hoy el mensaje principal de ambos dominios es de fabricante para terceros (B2B)**, y la tienda B2C parece un vestigio de la época de marca propia (la única URL de tienda hallada es de la colección otoño-invierno 2019-20, con un 61 % de descuento, lo que sugiere liquidación). Conviene confirmarlo con el cliente antes de planificar: no es lo mismo rehacer una web corporativa B2B que un e-commerce.
- Idiomas probables: español en puntotres.es (`/inicio/`) e inglés en puntotres.com (`/en/...`). El prefijo `/en/` y el slug `know-how-en` son el patrón típico de un plugin multilingüe de WordPress (Polylang o WPML), lo que sugiere que puntotres.com tiene también versión en español sin prefijo. No verificado.
- Moneda: solo se ha visto EUR. No hay indicio de multidivisa.
- `/tienda/` es el slug por defecto de la tienda de WooCommerce en español y la estructura `/tienda/<categoría>/<producto>/` es un permalink habitual de WooCommerce: indicio (no prueba) de WooCommerce en puntotres.com.
- No se puede afirmar que puntotres.net sea de la misma empresa: "PUNTO TRES SL" es un nombre genérico y el correo es de otro dominio. Tratar como posible homónimo ajeno hasta comprobarlo.
- No está claro si puntotres.es y puntotres.com son dos instalaciones distintas, la misma con dos dominios, o si una redirige a la otra.

### Gaps
- Si hay carrito, checkout y pasarela de pago operativos hoy (no se alcanzó ninguna página de carrito; el buscador no devolvió "añadir al carrito").
- Si `/tienda/` sigue enlazada desde el menú o es una sección huérfana que solo vive en el índice de Google.
- Relación exacta entre los dos dominios (redirecciones, canonical, misma instalación o no).
- Idiomas reales de cada dominio (¿catalán?, ¿francés?) y existencia de selector de idioma.
- Si existe área privada para clientes B2B.

---

## 2. Estructura del sitio: navegación, categorías, número de productos, tipos de página, páginas legales

### Takeaway
Solo se conoce la estructura por URLs indexadas: una web corporativa pequeña (inicio, about, know-how, contacto) con tres páginas legales en la versión inglesa de puntotres.com (aviso legal, privacidad, cookies), más una tienda antigua organizada por colecciones. No se encontraron condiciones de venta, devoluciones, blog ni localizador de tiendas, pero eso puede ser simplemente falta de acceso.

### Cited Findings
- Páginas corporativas indexadas en puntotres.com (versión EN): Home, About us, Know-how, Contact — [Home](https://puntotres.com/en/home/), [About us](https://puntotres.com/en/about-us/), [Know-how](https://puntotres.com/en/know-how-en/), [Contact](https://puntotres.com/en/contact/)
- Páginas legales indexadas en puntotres.com (versión EN): Legal notice, Privacy policy, Cookie policy — [Legal notice](https://puntotres.com/en/legal-notice/), [Privacy policy](https://puntotres.com/en/privacy-policy/), [Cookie policy](https://puntotres.com/en/cookie-policy/)
- El aviso legal identifica al titular como "Punto Tres", Carrer de la Indústria 585, 08918 Badalona, correo puntotres@puntotres.com, y cita el art. 10 de la Ley 34/2002 (LSSI-CE) (fragmento del buscador) — [Legal notice](https://puntotres.com/en/legal-notice/)
- La página About sitúa el origen en 1991 en un taller de Barcelona y habla de más de 30 años de experiencia (fragmento del buscador) — [About us](https://puntotres.com/en/about-us/)
- En puntotres.es la única URL indexada hallada es `/inicio/` — [puntotres.es/inicio](https://puntotres.es/inicio/)
- La tienda antigua se organiza por colección/temporada: `/tienda/coleccion-aw-19-20/<referencia>/`, con referencias tipo "96500S NAT-MR" como título de producto — [ficha 96500S](https://puntotres.com/tienda/coleccion-aw-19-20/96500s-nat-mr/)
- Datos societarios para el aviso legal de la web nueva: PUNTOTRES BAGS&BELTS, S.L. (sociedad unipersonal), CIF B67565291, C/ Indústria 585-587, 08918 Badalona — [Axesor](https://www.axesor.es/Informes-Empresas/9871629/PUNTOTRES_BAGSBELTS_SL.html), [Empresite](https://empresite.eleconomista.es/PUNTOTRES-BAGS-BELTS.html)
- La sociedad actual nace de una segregación publicada en el BORME en 2019: PUNTOTRES ACCESSORIS, S.L. (segregada) a PUNTOTRES BAGS & BELTS, S.L.U. (beneficiaria) — [BORME-C-2019-8682](https://www.boe.es/diario_borme/txt.php?id=BORME-C-2019-8682)
- Presencia social de la marca: Facebook `Puntotres.barcelona` y Pinterest `bolsospuntotres` — [Facebook](https://www.facebook.com/Puntotres.barcelona/mentions/), [Pinterest](https://es.pinterest.com/bolsospuntotres/)

### Inferences
- El aviso legal indexado nombra al titular como "Punto Tres" a secas; según el fragmento del buscador no aparecen razón social completa ni CIF. Si es así en la página real, **incumple el art. 10 LSSI-CE** que ella misma cita (exige denominación social, NIF y datos registrales). A verificar leyendo la página.
- Menú principal probable: Home / About us / Know-how / Contact (y quizá Tienda). Es deducción de las URLs, no del menú real.
- Con una sola ficha de producto indexada no se puede estimar el catálogo. Los títulos de producto son códigos internos (referencia + color), poco útiles para SEO y para un comprador.
- No apareció ninguna URL de blog, noticias, puntos de venta, condiciones de venta ni devoluciones. Si la tienda sigue vendiendo a consumidores, la ausencia de condiciones de venta y de información de desistimiento sería un incumplimiento de la normativa de consumo; si ya no vende, no aplica.

### Gaps
- Menú real, pie de página y árbol completo de páginas de ambos dominios.
- Número de productos, categorías y colecciones (requiere `sitemap.xml` o `/wp-json/wc/store/products`).
- Existencia de blog, página de tiendas, formulario de contacto, newsletter.
- Páginas legales de puntotres.es y versión española de las de puntotres.com; existencia de condiciones de venta y política de devoluciones.
- Contenido íntegro del aviso legal (razón social, CIF, datos registrales).

---

## 3. Tecnología detectada

### Takeaway
**Nada verificado.** No se obtuvo HTML ni cabeceras, y ningún perfil público (BuiltWith, Wappalyzer, SimilarWeb) de estos dominios apareció en el buscador. Lo único disponible son indicios de la forma de las URLs, compatibles con WordPress + WooCommerce + un plugin multilingüe.

### Cited Findings
- La ruta de producto `/tienda/coleccion-aw-19-20/96500s-nat-mr/` existe en el índice del buscador — [ficha 96500S](https://puntotres.com/tienda/coleccion-aw-19-20/96500s-nat-mr/)
- Las páginas en inglés cuelgan de `/en/` y una de ellas lleva el sufijo `-en` en el slug (`know-how-en`) — [Know-how](https://puntotres.com/en/know-how-en/)
- La portada de puntotres.es vive en `/inicio/` y la de puntotres.com en `/en/home/`, no en la raíz — [puntotres.es/inicio](https://puntotres.es/inicio/), [puntotres.com/en/home](https://puntotres.com/en/home/)

### Inferences
- `/tienda/` + permalinks por categoría es coherente con **WooCommerce** en español. Indicio, no prueba.
- El prefijo `/en/` con slugs duplicados terminados en `-en` es coherente con **Polylang** (cuando dos idiomas comparten slug, el editor suele añadir el sufijo a mano) o WPML. Indicio débil.
- Que la portada sea una página con slug (`/inicio/`, `/home/`) en lugar de la raíz es típico de WordPress con una página estática como portada y redirección o enlace de menú mal resuelto; es un pequeño defecto de SEO (URL de portada duplicada o no canónica).
- El enunciado dice "reportedly built on WordPress"; esta auditoría **no puede confirmarlo ni desmentirlo**.

### Gaps
- Versión de WordPress, tema, page builder (Elementor, Divi, WPBakery), plugins, versión de PHP.
- Plugin de tienda y métodos de pago (Redsys, Stripe, PayPal, Bizum).
- Hosting, CDN, servidor web, proveedor DNS y de correo.
- Analítica (GA4, GTM, píxel de Meta) y herramienta de banner de cookies (Complianz, CookieYes, Cookiebot).
- Todo ello se resuelve en minutos con acceso al HTML: ver comandos al final.

---

## 4. Postura de seguridad visible desde fuera

### Takeaway
**No se pudo observar nada.** Ninguna petición llegó al servidor (el 403 lo devolvió el proxy de la sesión, no la web), así que no hay datos sobre HTTPS, cabeceras ni exposición de endpoints de WordPress.

### Cited Findings
- El buscador indexa las URLs de ambos dominios con esquema `https://`, lo que indica que sirven por HTTPS — [puntotres.es/inicio](https://puntotres.es/inicio/), [puntotres.com/en/home](https://puntotres.com/en/home/)

### Inferences
- Si la tienda de 2019 sigue instalada pero sin mantenimiento, es el caso de riesgo clásico: WooCommerce y plugins sin actualizar con datos personales de clientes y pedidos dentro. Es una hipótesis razonable a comprobar, no un hallazgo.

### Gaps
- Certificado TLS (emisor, caducidad), redirección HTTP a HTTPS y de `www` a raíz.
- Cabeceras: HSTS, CSP, X-Frame-Options, X-Content-Type-Options, Referrer-Policy, Permissions-Policy.
- Exposición de `/wp-login.php`, `/xmlrpc.php`, `/wp-json/wp/v2/users`, `readme.html`, listado de directorios en `/wp-content/uploads/`.
- Divulgación de versiones (meta generator, `?ver=` en assets, cabecera `X-Powered-By`).

---

## 5. Calidad: diseño, móvil, imágenes, rendimiento, SEO, accesibilidad

### Takeaway
Sin acceso a la página no se puede valorar diseño, móvil, peso ni accesibilidad. Lo único evaluable desde el índice del buscador son señales de SEO, y son flojas: títulos genéricos ("Inicio", "PuntoTres", "Contact"), productos titulados con códigos internos y contenido antiguo de tienda aún indexado que contradice el posicionamiento B2B actual.

### Cited Findings
- El título indexado de la portada española es simplemente "Inicio" — [puntotres.es/inicio](https://puntotres.es/inicio/)
- El título indexado de la portada inglesa es "PuntoTres", sin descriptor de actividad — [puntotres.com/en/home](https://puntotres.com/en/home/)
- Las páginas interiores se titulan solo "About us", "KNOW-HOW", "Contact", "Legal notice", sin nombre de marca ni palabra clave — [About us](https://puntotres.com/en/about-us/), [Know-how](https://puntotres.com/en/know-how-en/), [Contact](https://puntotres.com/en/contact/)
- El producto indexado se titula "96500S NAT-MR - Puntotres Barcelona" (código de referencia y color) — [ficha 96500S](https://puntotres.com/tienda/coleccion-aw-19-20/96500s-nat-mr/)
- Una búsqueda por el nombre del dominio y por la marca no devolvió la web oficial entre los primeros resultados; salieron antes Vinted, Facebook, TV3, Wallapop y directorios de empresas — [Vinted](https://www.vinted.es/items/800815176-bolso-de-piel-marron-marca-puntotres), [3cat](https://www.3cat.cat/tv3/la-riera-es-vesteix-amb-bolsos-de-puntotres/noticia/3036075/), [Kompass](https://es.kompass.com/c/puntotres-bags-belts/es990008954579/)
- Los directorios de terceros muestran datos de contacto incoherentes entre sí (razón social antigua "Puntotres Accessoris", distintos correos, Barcelona frente a Badalona) — [Metrópoli Abierta](https://metropoliabierta.elespanol.com/guia/p/puntotres-accessoris-badalona-7217638/), [Empresite](https://empresite.eleconomista.es/PUNTOTRES-BAGS-BELTS.html)

### Inferences
- Los títulos sin marca ni palabra clave sugieren que no hay plugin de SEO configurado (o está con valores por defecto) y que probablemente faltan meta descripciones trabajadas. A verificar en el HTML.
- Hay **incoherencia de marca visible para Google**: la portada vende servicios B2B a marcas de lujo mientras sigue indexada una ficha de outlet a 90 EUR. Para un fabricante que busca clientes premium es una debilidad de imagen.
- La grafía de la marca varía entre "Puntotres", "PuntoTres", "Punto Tres" y "PUNTOTRES" en la propia web y en directorios, lo que diluye la búsqueda de marca.
- Dos dominios con contenido equivalente en idiomas distintos, sin que se haya podido ver `hreflang`, es un riesgo de contenido duplicado o de señales repartidas.

### Gaps
- Diseño y estética, experiencia móvil, calidad de imágenes: imposibles de juzgar sin ver la página.
- Rendimiento (LCP, CLS, peso, número de peticiones): la API de PageSpeed devolvió 429; repetir con clave de API o desde el navegador.
- Meta descripciones, datos estructurados (Organization, Product), `hreflang`, canonical, `sitemap.xml`, `robots.txt`.
- Accesibilidad: textos alternativos, contraste, jerarquía de encabezados, navegación por teclado.
- Tráfico real y consultas por las que posiciona (requiere Search Console del cliente).

---

## 6. Qué habría que migrar

### Takeaway
Con lo visto, el contenido a migrar es pequeño en lo corporativo (cuatro o cinco páginas en dos idiomas más tres legales), y la incógnita grande es la tienda antigua: si conserva clientes y pedidos, hay obligaciones de protección de datos y de conservación que decidir antes de apagarla.

### Cited Findings
- URLs indexadas que necesitarán redirección 301 o decisión explícita: `puntotres.es/inicio/`; `puntotres.com/en/home/`, `/en/about-us/`, `/en/know-how-en/`, `/en/contact/`, `/en/legal-notice/`, `/en/privacy-policy/`, `/en/cookie-policy/`; y `puntotres.com/tienda/coleccion-aw-19-20/...` — [puntotres.es/inicio](https://puntotres.es/inicio/), [puntotres.com/en/home](https://puntotres.com/en/home/), [ficha 96500S](https://puntotres.com/tienda/coleccion-aw-19-20/96500s-nat-mr/)
- Mensajes y cifras que la web actual ya comunica y que la nueva querrá conservar: "strategic partner in leather goods", más de 700 colecciones, más de 30 años, origen en 1991, proceso de briefing a logística, curtidurías certificadas LWG, producción limitada y a gran escala, aplicaciones a medida (herrajes, grabados, packaging) — [Home](https://puntotres.com/en/home/), [About us](https://puntotres.com/en/about-us/), [Know-how](https://puntotres.com/en/know-how-en/), [Contact](https://puntotres.com/en/contact/)
- Las fichas de producto antiguas contienen datos estructurables: referencia, color, medidas, composición, precio y precio rebajado — [ficha 96500S](https://puntotres.com/tienda/coleccion-aw-19-20/96500s-nat-mr/)
- Material externo reutilizable como prueba social: proyecto de la planta de fabricación de 1.004 m2 en Badalona (IDP) y aparición de los bolsos en la serie "La Riera" de TV3 — [IDP](https://www.idp.es/proyectos/planta-de-fabricacion-de-articulos-de-marroquineria-de-piel-de-puntotres-en-badalona-barcelona/), [3cat](https://www.3cat.cat/tv3/la-riera-es-vesteix-amb-bolsos-de-puntotres/noticia/3036075/)

### Inferences
- Inventario probable a migrar: textos corporativos ES y EN, fotografías (taller, producto, equipo), logotipo, páginas legales (a reescribir con razón social y CIF correctos), formulario de contacto, y un mapa de redirecciones 301 de todas las URLs indexadas en ambos dominios.
- La tienda antigua exige una decisión de negocio, no técnica: (a) retirarla y redirigir sus URLs, (b) conservarla como archivo de colecciones sin venta, o (c) relanzar la venta directa. Si hay base de datos de clientes y pedidos, antes de apagar hay que exportarla, y aplicar los plazos de conservación fiscal y de supresión del RGPD.
- Hay que decidir el dominio canónico (.es, .com o ambos por idioma) y cuidar que el cambio no afecte al correo (`@puntotres.com`) ni a subdominios en uso. El propio repositorio de este proyecto prevé `modelos.puntotres.com` para la app interna, así que la zona DNS de puntotres.com tiene más inquilinos que la web.

### Gaps
- Volumen real: número de páginas, productos, imágenes y tamaño de la biblioteca de medios.
- Si existen clientes registrados, pedidos, suscriptores de newsletter o envíos de formulario almacenados.
- Lista completa de URLs indexadas y enlaces entrantes (Search Console o un rastreo con acceso).
- Quién gestiona hoy hosting, dominio y DNS, y si hay acceso de administrador a WordPress.

---

## Anexo: comprobaciones pendientes (pasivas, de solo lectura) para cuando haya acceso

Ejecutar desde un equipo con salida a Internet, o tras permitir los cuatro hosts en la sesión. Son peticiones GET/HEAD normales, sin login ni fuzzing.

```bash
for d in puntotres.es www.puntotres.es puntotres.com www.puntotres.com; do
  curl -sIL -A "Mozilla/5.0" "https://$d/"            # redirecciones y cabeceras de seguridad
done
curl -s https://puntotres.com/robots.txt
curl -s https://puntotres.com/sitemap.xml ; curl -s https://puntotres.com/wp-sitemap.xml ; curl -s https://puntotres.com/sitemap_index.xml
curl -s https://puntotres.com/ | grep -Eio 'generator[^>]+|wp-content/(themes|plugins)/[a-z0-9_-]+' | sort -u
curl -s https://puntotres.com/wp-json/ | head -c 2000                # namespaces = plugins activos (wc/, elementor/, yoast/...)
curl -sI https://puntotres.com/wp-login.php ; curl -sI https://puntotres.com/xmlrpc.php
curl -s  https://puntotres.com/wp-json/wp/v2/users | head -c 500     # ¿enumera usuarios?
curl -s "https://puntotres.com/wp-json/wc/store/products?per_page=1" -D - | grep -i x-wp-total   # nº de productos
```
Repetir lo mismo contra `puntotres.es`. Para rendimiento: PageSpeed Insights (móvil y escritorio) sobre ambas portadas y una ficha de producto.
