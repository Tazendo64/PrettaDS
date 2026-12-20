FROM python:3.12-slim
WORKDIR /app
COPY nexus_master_server.py .
EXPOSE 55435/udp
EXPOSE 55436/udp
EXPOSE 5353/udp
EXPOSE 8080/tcp
CMD ["python3", "-u", "nexus_master_server.py"]
