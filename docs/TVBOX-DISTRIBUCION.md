# Vicro TV Box — decisión de distribución (Fase 2, sin Release)

Fecha: 2026-12-27. Rama: `vicro-tvbox`. No se publica Release hasta que
Bryan confirme esta decisión.

## Recomendación: aplicación independiente

Si TV Box será producto separado (venta/instalación en boxes de clientes),
conviene independiente de la móvil:

- Paquete propio: `com.vicro.iptv.tvbox` (debug: `com.vicro.iptv.tvbox.debug`),
  para coexistir con la móvil y no reemplazarse entre sí.
- Etiqueta propia: «Vicro TV Box», banner leanback propio.
- Versionado propio: `versionCode`/`versionName` de la línea TV Box.
- Firma propia guardada en secretos de Actions (nunca en el repo), distinta
  de la móvil; cambiarla después obligaría a desinstalar en clientes.
- Actualizador propio: manifiesto `version-tvbox.json` y tags `tvbox-v*`;
  nunca apuntar al `version.json` móvil (una TV Box no debe actualizarse a
  la app de celular ni al revés).
- Workflow de Release firmado separado, solo desde `vicro-tvbox`.
- Consecuencia: al ser otro paquete, el primer ingreso pide login nuevo
  (no hereda sesión/favoritos de la móvil en el mismo aparato).

## Alternativa: unificada

Un solo paquete/versión/canal para celular y TV Box. Menos mantenimiento,
pero: no coexisten, el landscape forzado y los cambios D-pad viajan a la
móvil, y una regresión TV puede romper clientes de celular. No recomendada
si se vende aparte.

## Pendiente antes de Release

1. Confirmación de Bryan: independiente o unificada.
2. Firma debug estable en secretos + huella verificada en CI (instala-encima).
3. Pruebas en TV Box real con control: D-pad, OK, BACK, zapping,
   MPEG-2/MP2, H.264, HEVC, audio, sin cierres.
4. Recién entonces: flavor/paquete, workflow firmado y Release.
