# Install and build

## Put the app on a phone

Needs Android 8.0 or newer.

1. Copy `ScamShield-phones.apk` to the phone, for example by USB or a cloud drive.
2. Open it from the Files app. Android asks for permission to install from that app. Allow it, then go back and tap Install.
3. Play Protect may warn that it does not know the developer. That is expected for an app outside Google Play.
4. Turn the install permission off again afterwards. ScamShield tells people to install only from trusted sources, so be ready to explain this at a demo.
5. On first start, read and accept the terms. Declining closes the app.
6. To check incoming messages, turn on live protection and choose *Allow in Android settings*. On Android 13 or newer, an app installed from a file is blocked with "Restricted setting". Open App info, tap the three dots, choose *Allow restricted settings*, then try again.

Installing version 2 over version 1 keeps saved scans.

With a cable and USB debugging on:

```bash
adb install -r ScamShield-phones.apk
```

For an emulator on a computer, use `ScamShield-release.apk`. It is the same app with the parts for Intel and AMD chips added, which doubles its size.

The debug and release builds have different IDs, so both can be installed.

## Build it yourself

GitHub Actions builds every push. Open the latest *Android* run and download the `apks` artifact.

Locally you need JDK 17 and the Android SDK (platform 36), on an x86-64 computer.

Optional settings for a build: `SCAMSHIELD_API_URL` builds the app for another server than the hosted one, and `SCAMSHIELD_CONTACT` puts your name and email in the terms and privacy policy. Set the contact before any public release.

```bash
cd android
./gradlew :engine:test :app:testDebugUnitTest   # unit tests
./gradlew :app:assembleDebug                    # app/build/outputs/apk/debug
```

For a signed release, set these first. The key file holds the private key and certificate:

```bash
openssl pkcs12 -export -in scamshield-signing.pem -name scamshield -out release.p12
export SCAMSHIELD_KEYSTORE=$PWD/release.p12 SCAMSHIELD_KEY_ALIAS=scamshield
export SCAMSHIELD_STORE_PASSWORD=... SCAMSHIELD_KEY_PASSWORD=...
./gradlew :app:assembleRelease :app:bundleRelease
```

Keep the signing key safe. Without it you cannot update an installed app.

## Run the server

```bash
cp backend/.env.example backend/.env      # fill in DATA_KEY and, for scam.ai, SCAMAI_API_KEY
echo "POSTGRES_PASSWORD=$(openssl rand -hex 24)" > .env
docker compose up -d --build
curl http://127.0.0.1:8000/api/v1/system/status
```

Put an HTTPS proxy such as Caddy in front, then enter its address in the app under Settings, Where checks run. *Test connection* shows whether scam.ai is active.

**scam.ai key.** Create a universal key in your scam.ai dashboard and put it only in `backend/.env`. Never put it in the app, in a chat or in the repository. Checks use prepaid credits, so `SCAMAI_DAILY_LIMIT` (500 by default) caps them. Without a key the server still works and results say that scam.ai took no part.

Without Docker:

```bash
cd backend && pip install -r requirements-dev.txt
export DATABASE_URL=postgresql+psycopg://user@localhost/scamshield ENVIRONMENT=development
alembic upgrade head && uvicorn app.main:app
```

Useful commands: `python -m app.cli sync` (official lists), `purge` (retention), `register-model`, `reports` (items reported by several phones) and `reject ID` (hide one).
