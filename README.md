# Garras — Gestor de contraseñas offline y Autofill anti-phishing

Aplicación Android 100% offline del ecosistema **Noctua Security** (`com.noctuasilens.claves`).

## Garantías de privacidad y seguridad
- **Sin permiso `INTERNET`**: cero tráfico de red, cero telemetría, cero analíticas, cero anuncios.
- **Cifrado local**: `AndroidKeyStore` + **AES-256-GCM** con AAD (`com.noctuasilens.claves:vault:v1`) y escritura atómica.
- **Autofill nativo anti-phishing**: `GarrasAutofillService` (`BIND_AUTOFILL_SERVICE`) coincide únicamente paquetes Android y dominios web exactos. Rechaza sitios falsos (`evil-bank.com`, `bank.com.attacker.net`) y se cierra al instante (`fail-closed`) cuando la bóveda está bloqueada.
- **Respaldo portátil cifrado**: archivos `.noctuavault` con **PBKDF2-HMAC-SHA256 (310,000 iteraciones)** y **AES-256-GCM**.
- **Importación CSV local**: compatible con Chrome, Firefox y Bitwarden (límite de 2 MB).
- **Portapapeles sensible**: marcado `IS_SENSITIVE` en Android 13+ con auto-limpieza configurable (30 / 45 / 60s).
- **Protección visual**: `FLAG_SECURE` activable, bloqueo biométrico / PIN del sistema y tres personalidades visuales (`CLASSIC`, `MANGA`, `TACTICAL`).

## Compilación
Requiere el proyecto hermano `../noctua-core` en el mismo directorio (`C:\Dev\Noctua`).

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

## Privacidad y soporte
- Política de Privacidad (LFPDPPP, México): `https://racostam4.github.io/Garras/privacy.html`
- Privacidad / Derechos ARCO: `privacidad@noctuasecurity.org`
- Soporte: `soporte@noctuasecurity.org`
