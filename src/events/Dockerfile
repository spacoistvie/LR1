FROM python:3.12-slim
WORKDIR /app
COPY src/events/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY src/events/*.py ./
COPY docs/schema ./schema
COPY docs/api/openapi.yaml ./
CMD ["python", "service.py"]
