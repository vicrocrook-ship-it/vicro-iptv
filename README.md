# Vicro TV · La innovación

Reproductor IPTV en el navegador. Solo ingreso Xtream Codes, con las
credenciales de tu propio IPTV. Sin listas M3U.

## Cómo se entra

Escribe **tu** servidor, usuario y contraseña Xtream Codes
(los que te dio tu proveedor IPTV).

- Tus credenciales **no van dentro del código**: las escribes tú al
  entrar y solo viajan a tu servidor IPTV.
- La contraseña no se guarda, salvo que marques «Recordar también la
  contraseña en este dispositivo» (queda sin cifrar en ese aparato).
- No se usa ningún proxy público de terceros.

## Servidor http + página https: tu puente gratis

Si tu servidor es **http** y la página se abre en **https**, el
navegador bloquea la mezcla. Para eso está el campo **Puente**: pega
la dirección de tu propio puente (un Cloudflare Worker gratis en tu
cuenta, código en `worker.js` y guía paso a paso en
`GUIA-PUENTE-CELULAR.md`). La página habla https con tu puente y tu
puente habla http con tu servidor. La dirección del puente queda
guardada en ese dispositivo.

Si dejas el campo Puente vacío, la conexión es directa como antes
(sirve para servidores https o abriendo el archivo local).

## Qué trae

En vivo, películas y series (si tu cuenta los tiene), categorías,
buscador, favoritos por cuenta, guía corta (EPG) cuando el servidor
la entrega, reproductor HLS y pantalla completa. Sirve en celular y TV.

## Si no conecta

- **Clave mala:** la app lo dice; revisa usuario/contraseña con tu proveedor.
- **Servidor http sin puente:** pega la dirección de tu puente.
- **CORS sin puente:** algunos servidores no dejan conectar directo
  desde el navegador; con tu puente eso se resuelve.
- Nunca metas tu clave en proxies públicos de terceros.
<!-- ci: trigger Android Debug APK 2026-12-27 -->
<!-- ci: trigger Android Debug APK vicro-tvbox -->
