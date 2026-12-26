# Install and build

## Put the app on a phone

Needs Android 8.0 or newer.

1. Copy `ScamShield-release.apk` to the phone, for example by USB or a cloud drive.
2. Open it from the Files app. Android asks for permission to install from that app. Allow it, then go back and tap Install.
3. Play Protect may warn that it does not know the developer. That is expected for an app outside Google Play.
4. Turn the install permission off again afterwards. ScamShield itself tells people not to install APKs from strangers, so be ready to explain this at a demo.

With a cable and USB debugging on:

```bash
adb install -r ScamShield-release.apk
```

The debug and release builds have different IDs, so both can be installed.

## Build it yourself

GitHub Actions builds every push. Open the latest *Android* run and download the `apks` artifact.

Locally you need JDK 17 and the Android SDK (platform 36), on an x86-64 computer. Google does not publish the build tools for ARM Linux, so a Raspberry Pi cannot build the APK.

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
cp backend/.env.example backend/.env      # fill in the secrets
echo "POSTGRES_PASSWORD=$(openssl rand -hex 24)" > .env
docker compose up -d --build
curl http://127.0.0.1:8000/api/v1/system/status
```

Put an HTTPS proxy such as Caddy in front, then enter its address in the app under Settings, Where checks run.

Without Docker:

```bash
cd backend && pip install -r requirements-dev.txt
export DATABASE_URL=postgresql+psycopg://user@localhost/scamshield ENVIRONMENT=development
alembic upgrade head && uvicorn app.main:app
```

In development, emailed codes are written to `backend/outbox/` when no SMTP server is set.

Useful commands: `python -m app.cli sync` (official lists), `purge` (retention), `register-model`, `demo` and `demo-clear` (dashboard rows labelled as demonstration data).

For a Raspberry Pi, see `edge/README.md`.
