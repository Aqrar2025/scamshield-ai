# Raspberry Pi 5 edge service

Runs the same detection engine as the phone and the server, on your own network. The app works without it.

## Set up

```bash
git clone <this repository> && cd scamshield-ai
docker compose -f edge/docker-compose.yml up -d --build
curl http://127.0.0.1:8000/api/v1/system/status
```

The release app only accepts HTTPS. The simplest way to get a trusted certificate on a home network is Tailscale:

```bash
sudo tailscale serve --bg 8000
```

It prints an address such as `https://pi.your-tailnet.ts.net`. In the app open Settings, Where checks run, On my own device, enter that address, tap Test connection, tick the consent box and save.

For development only, the debug build also accepts plain HTTP: start with `EDGE_BIND=0.0.0.0` and use `http://<pi address>:8000`.

## What it does

- **Offline:** analysis needs no internet. `RDAP_ENABLED` is off, so nothing is looked up.
- **Health:** the app shows model version, uptime and typical check time from `/api/v1/system/status`.
- **Fallback:** if the Pi is unreachable the phone checks locally. A cloud server is used only if you turned that on.
- **Optional local LLM:** install Ollama on the Pi, pull a small model, and start with `LLM_PROVIDER=ollama`. It rephrases findings through `/api/v1/analyze/explain` and cannot change a score.
- **Hailo-8L:** not needed. The shipped model takes well under a millisecond of CPU per message on a cloud core. An accelerator would only matter for the transformer, which this project has not ported to Hailo.

Speed on a real Pi 5 has not been measured yet. Run `python ml/bench.py` on the device and add the result to the research report.
