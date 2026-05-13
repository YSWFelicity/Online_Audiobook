# 听书 (Tingshu) — Audiobook Platform

A Spring Cloud microservices backend for an audiobook listening platform.

## Tech Stack

- **Java** 17
- **Spring Boot** 3.0.5
- **Spring Cloud** 2022.0.2
- **Spring Cloud Alibaba** 2022.0.0.0-RC2 (Nacos for config & discovery)
- **MyBatis-Plus** 3.5.3.1 + **MySQL** 8.0.30
- **Redisson** 3.20.0 (Redis client)
- **Kafka** 3.1.0 (Spring Kafka 3.0.4)
- **MinIO** 8.2.0 (object storage)
- **Tencent Cloud VOD** 2.1.4 (video on demand)
- **XXL-Job** 2.4.0 (distributed task scheduling)
- **WeChat Pay** (wechatpay-java 0.2.9)
- **Knife4j** 4.1.0 (OpenAPI 3 documentation)

## Project Structure

```
tingshu/
├── common/             # Shared utilities
│   ├── common-log      # Logging
│   ├── common-util     # General utilities
│   ├── kafka-util      # Kafka helpers
│   ├── service-util    # Service-layer base classes
│   └── spring-security # Auth utilities
├── model/              # Shared entity / DTO / VO definitions
├── server-gateway/     # API gateway
├── service/            # Business microservices
│   ├── service-account   # Account management
│   ├── service-album     # Albums / audiobooks
│   ├── service-comment   # Comments
│   ├── service-dispatch  # Job dispatch
│   ├── service-live      # Live streaming
│   ├── service-order     # Orders
│   ├── service-payment   # Payment (WeChat Pay)
│   ├── service-search    # Search
│   ├── service-system    # System administration
│   └── service-user      # Users
├── service-client/     # Feign clients for inter-service calls
└── Resource/           # Nacos config templates (DEFAULT_GROUP/*.yaml)
```

## Prerequisites

Before building, install and start:

- JDK 17
- Maven 3.6+
- MySQL 8.x
- Redis
- Nacos Server
- Kafka
- MinIO
- (Optional) XXL-Job admin

You also need to manually install `pinyin4j` to your local Maven repo:

```bash
mvn install:install-file \
  -Dfile=/path/to/pinyin4j-2.5.0.jar \
  -DgroupId=com.belerweb \
  -DartifactId=pinyin4j \
  -Dversion=2.5.0 \
  -Dpackaging=jar
```

## Configuration

Service configs are loaded from **Nacos**. Templates are in `Resource/DEFAULT_GROUP/`:

- `server-gateway-dev.yaml`
- `service-account-dev.yaml`
- `service-album-dev-example.yaml` (copy to `service-album-dev.yaml` and fill in secrets)
- `service-comment-dev.yaml`
- `service-dispatch-dev.yaml`
- `service-live-dev.yaml`
- `service-order-dev.yaml`
- `service-payment-dev.yaml`
- `service-search-dev.yaml`
- `service-system-dev.yaml`
- `service-user-dev.yaml`

Import these into your Nacos `DEFAULT_GROUP` namespace before starting services.

## Build

From the project root:

```bash
mvn clean install -DskipTests
```

## Run

Start `server-gateway` first, then each service module. Each service module is a Spring Boot application — run its `*Application` main class from your IDE, or:

```bash
cd service/service-user
mvn spring-boot:run
```

## API Docs

Once a service is running, Knife4j UI is available at:

```
http://<host>:<port>/doc.html
```

## License

Internal project.
