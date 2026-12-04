FROM python:3.12-slim AS builder
WORKDIR /build
COPY src/events/requirements.txt .
RUN pip install --no-cache-dir --prefix=/install -r requirements.txt

FROM python:3.12-slim AS runtime
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /app
COPY --from=builder /install /usr/local
COPY src/events/*.py ./
COPY docs/schema ./schema
COPY docs/api/openapi.yaml ./
USER 1001:1001
EXPOSE 8080
CMD ["python", "service.py"]
