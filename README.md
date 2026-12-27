# Casa

App Android que abre el panel del servidor de casa (Homepage, http://192.168.1.62:3000).

- Si llega al panel (en casa o con Tailscale activo), lo abre directamente.
- Si no, pide a Tailscale que conecte (`com.tailscale.ipn.CONNECT_VPN`) y espera hasta 20 s.
- Los enlaces a otros servicios (Proxmox, Home Assistant, Immich…) se abren en el navegador.

## Publicar una versión
Crear una etiqueta `v1`, `v2`… → GitHub Actions compila, firma y publica `casa.apk` en Releases.
El servidor "Apps de casa" (http://192.168.1.61) la descarga cada lunes.

Secretos necesarios en el repositorio: `KEYSTORE_BASE64` y `KEYSTORE_PASSWORD`.
