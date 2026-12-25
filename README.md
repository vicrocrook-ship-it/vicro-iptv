# VICRO IPTV — unificado

Une los dos reproductores web anteriores (PROYECTO-WEB-IPTV y vicro-iptv) en uno solo.
Solo ingreso Xtream Codes, con las credenciales de tu propio IPTV.

## Cómo se entra

Abre `index.html` y escribe **tu** servidor, usuario y contraseña Xtream Codes
(los que te dio tu proveedor IPTV).

- Tus credenciales **no van dentro del código** y no se suben a ningún lado:
  la app se conecta directo desde tu navegador a tu servidor.
- La contraseña no se guarda, salvo que marques «Recordar también la
  contraseña en este dispositivo» (queda sin cifrar en ese aparato).
- No se usa ningún proxy de terceros con tus credenciales.

## Qué trae

En vivo, películas y series (si tu cuenta los tiene), categorías, buscador,
favoritos por cuenta, guía corta (EPG) cuando el servidor la entrega,
reproductor HLS y pantalla completa. Sirve en celular y TV.

## Si no conecta

- **Clave mala:** la app lo dice; revisa usuario/contraseña con tu proveedor.
- **Servidor http + página https:** el navegador bloquea la mezcla. Abre el
  archivo local, usa una página http o pide servidor https a tu proveedor.
- **CORS:** algunos servidores IPTV no dejan conectar desde el navegador.
  En ese caso la cuenta rinde mejor en una app IPTV de celular/TV, o haría
  falta un servidor propio (backend) en el futuro. Nunca metas tu clave en
  proxies públicos de terceros.

## Publicado

Publicado en GitHub Pages desde el repo `vicro-iptv`. El código queda público,
pero **tus credenciales no van dentro**: las escribes tú cada vez que entras
(o quedan solo en tu dispositivo si marcas recordar).
