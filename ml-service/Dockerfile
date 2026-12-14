FROM python:3.12-slim AS base
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 PIP_NO_CACHE_DIR=1
WORKDIR /srv

COPY requirements.txt .
RUN pip install -r requirements.txt

COPY app ./app
COPY training ./training
COPY datasets ./datasets

# Entraîne le vocabulaire TF-IDF et évalue les approches PENDANT le build : l'artefact correspond ainsi
# exactement à la version de scikit-learn installée dans l'image (aucun fichier binaire versionné dans Git).
RUN python -m training.train

RUN useradd -r -u 1001 mluser && chown -R mluser /srv
USER mluser
EXPOSE 8000
HEALTHCHECK --interval=10s --timeout=5s --retries=10 \
  CMD python -c "import urllib.request,sys; sys.exit(0 if urllib.request.urlopen('http://127.0.0.1:8000/health', timeout=3).status == 200 else 1)"
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
