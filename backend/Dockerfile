# Build from the repository root: docker build -f backend/Dockerfile -t scamshield-api .
FROM python:3.13-slim
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 SHARED_DIR=/srv/shared
WORKDIR /srv/backend
COPY backend/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt && useradd --system --uid 10001 app
COPY shared/detection.json shared/model.json /srv/shared/
COPY ml/reports/evaluation.json /srv/ml/reports/
COPY ml/data/challenge_dev.tsv ml/data/challenge_frozen.tsv /srv/ml/data/
COPY backend/app app
COPY backend/alembic alembic
COPY backend/alembic.ini .
USER app
EXPOSE 8000
HEALTHCHECK --interval=30s --timeout=3s CMD ["python", "-c", "import urllib.request as u; u.urlopen('http://127.0.0.1:8000/health', timeout=2)"]
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000", "--no-access-log", "--no-server-header"]
