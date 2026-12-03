# ShopStream - CS2 skin shop

This is a small Spring Boot microservices project for a fictional Counter-Strike 2 skin shop. It covers Steps 1 to 4 and Step 5 tasks 1 to 3 from the semester project brief.

The example prices and stock counts are made up for the demo. This project is a learning exercise: it does not connect to Steam, transfer real items, take payments, or send real emails.

## Start the project

You need Docker Desktop running. Open a terminal in this folder and run:

```powershell
docker compose up --build
```

The first build downloads the base images and Java libraries, so it can take a while. The containers stay in the foreground and show their logs. Press `Ctrl+C` to stop them.

Compose has local development passwords as defaults, so the command above works without an extra setup step. To use your own local values, copy `.env.example` to `.env` and edit the values. `.env` is ignored by Git. These defaults are for a laptop demo only.

To start in the background, add `-d`:

```powershell
docker compose up --build -d
```

Then see the logs with `docker compose logs -f` and stop the services with `docker compose down`. The named volumes keep the databases and indexes when the containers stop. Do not add `-v` to `down` unless you really want to erase that saved demo data.

## Services and ports

| Service | Port | What it does | Its data |
| --- | ---: | --- | --- |
| `product-service` | 8081 | Skin catalogue, stock, product REST API, and cached product reads | Its own MySQL database; Redis cache entries |
| `order-service` | 8082 | Makes an order, looks up product prices, and tracks pending/final status | Its own MySQL database |
| `notification-service` | 8083 | Logs a pretend email when an order is confirmed or rejected | Kafka consumer only; no database |
| `search-service` | 8084 | Searches the catalogue by text, category, and price | Elasticsearch product index |
| `cart-service` | 8085 | Adds, changes, removes, expires, and checks out cart items | Redis cart records |
| `discovery-server` | 8761 | Eureka registry for the business services | In-memory registry |
| `config-server` | 8888 | Serves shared and per-service settings from `config-repo/` | YAML files in this repository |

Compose starts two product-service containers, registered under the same `product-service` name in Eureka. Only the first is published on port 8081; Feign can balance calls between both registered instances. The five business-service ports plus the Eureka and Config Server ports are published for local use. Kafka, MySQL, Elasticsearch, and Redis remain on the internal Compose network.

Open the Eureka dashboard at `http://localhost:8761`. The Config Server can show a service's loaded configuration at `http://localhost:8888/product-service/default`. The settings are served from `config-repo/`; edit those files and rebuild the config-server image for changes to appear.

## Try the skin catalogue

The product service adds a small sample catalogue the first time its database is empty. Prices use demo dollars. In PowerShell:

```powershell
Invoke-RestMethod http://localhost:8081/products
```

Get one product (the example data starts with product ID `1`):

```powershell
Invoke-RestMethod http://localhost:8081/products/1
```

Search by text, optional category, optional minimum/maximum price, and page:

```powershell
Invoke-RestMethod 'http://localhost:8084/search?text=knife&category=Knives&minPrice=100&maxPrice=500&page=0&size=12'
```

Search is eventually consistent: a product is copied into Elasticsearch from a Kafka event, so a short delay after startup or a product change is normal.

## Try a cart and checkout

Add 1 of product 1 to a cart for a made-up user ID:

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8085/carts/demo-user/items -ContentType 'application/json' -Body '{"productId":1,"quantity":1}'
```

View it:

```powershell
Invoke-RestMethod http://localhost:8085/carts/demo-user
```

Checkout:

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8085/carts/demo-user/checkout
```

Checkout creates a `PENDING` order and returns its ID. The cart is cleared when the order service accepts that request. The product service then checks/reserves stock through Kafka. Look up the order using the returned ID:

```powershell
Invoke-RestMethod http://localhost:8082/orders/PASTE_ORDER_ID_HERE
```

The status changes to `CONFIRMED` or `REJECTED` after the stock result arrives. The notification service prints one pretend email for that final status in its logs.

## Main API routes

Each application also has GET /status, which returns its service name and "running". For example, http://localhost:8081/status should return {"service":"product-service","status":"running"}. This is a simple app response; it does not check whether its database, broker, or cache is healthy.

### Products (`product-service`)

- `GET /products` - list skins
- `GET /products/{id}` - read one skin (cached in Redis)
- `POST /products` - add a skin
- `PUT /products/{id}` - replace a skin's details
- `DELETE /products/{id}` - remove a skin

The create/update JSON body has `name`, `description`, `category`, `price`, and `stock`, for example:

```json
{
  "name": "M4A1-S | Printstream",
  "description": "White finish with bright details",
  "category": "Rifles",
  "price": 84.25,
  "stock": 7
}
```

### Orders (`order-service`)

- `POST /orders` - accept a list of product IDs and quantities; starts as `PENDING`
- `GET /orders/{id}` - read the current order and its status

Example request:

```json
{
  "items": [
    {"productId": 1, "quantity": 1},
    {"productId": 2, "quantity": 2}
  ]
}
```

### Carts (`cart-service`)

- `GET /carts/{userId}` - get a cart (a missing cart is returned empty)
- `POST /carts/{userId}/items` - add an item; repeated adds increase its quantity
- `PUT /carts/{userId}/items/{productId}` - set an item's quantity
- `DELETE /carts/{userId}/items/{productId}` - remove an item
- `DELETE /carts/{userId}` - empty the cart
- `POST /carts/{userId}/checkout` - send its items to the order service

Cart records expire after **7 days**. The value is set in `Cart.java` with `@TimeToLive`.

## How the code fits together

- `pom.xml` is the Maven parent project. It lists the five application modules and keeps them on the same Java and Spring Boot versions.
- `.dockerignore` keeps the assignment PDF, local Maven build output, and local settings out of Docker build contexts.
- Each service's `pom.xml` lists only the Spring features that service uses. `src/main/java` contains that service's Java code and `src/main/resources/application.yml` contains its port, database/broker settings, and environment variable names.
- Each `Dockerfile` builds one service into a Java image. The root `docker-compose.yml` starts those images and the databases/broker/index/cache, connects them to a private Compose network, and gives persistent data its own named volume.
- `product-service` owns product records and stock. Its controller exposes CRUD routes; its service publishes product events and uses a pessimistic database lock when reserving stock. It remembers processed order IDs so a repeated `OrderPlaced` event does not subtract stock twice.
- `order-service` owns order records. It asks the product API for the current prices, saves an order as `PENDING`, and publishes `OrderPlaced`. It later consumes the stock result and changes the order to `CONFIRMED` or `REJECTED`.
- `notification-service` listens to the order and inventory topics. At this stage an “email” is just one log line; no email account or provider is involved.
- `search-service` listens to product events and writes them to an Elasticsearch index. Its `ProductDocument` defines the text, keyword, double, and integer fields. `SearchController` builds a combined query and page request.
- `cart-service` stores a cart per user ID in Redis. It calls the product service to check an added item and calls the order service at checkout. It only removes the saved cart after the order request succeeds.
- Each service has a small `StatusController` with a `GET /status` route. It returns the app's name and a running message, which is handy when opening each service in a browser.
- `discovery-server` runs Eureka so services can register with their application names. The product service runs twice to make the Feign calls exercise discovery and load balancing.
- `config-server` serves shared broker, discovery, and Kafka topic settings from `config-repo/application.yml`. Per-service files hold database URLs and settings specific to that application.
- The order and cart services use Feign interfaces (`ProductClient` and `OrderClient`) so they address other services by name rather than by host URL.
- `ProductTopics.java` declares the three Kafka topics with three partitions. JSON events use the order/product ID as their Kafka key, so events for the same ID use the same partition.
- `SampleProducts.java` provides example CS2 finishes when the product database is new. You can use the product API to edit or remove them.
- `.env.example` shows optional local settings. Do not commit your actual `.env` file.

## Assignment steps covered

| Step | Included here |
| --- | --- |
| 1 - Docker | Product and order REST APIs, separate MySQL databases, Dockerfiles, environment-based settings, named volumes |
| 2 - Kafka | Three topics, three partitions each, keyed JSON events, asynchronous order/inventory results, notification log consumer, repeated-order stock protection |
| 3 - Elasticsearch | Single-node development container, product event indexing, explicit mapping, text/category/price/paging search |
| 4 - Redis | Password-protected Redis, expiring carts, cart API and checkout, cached product reads with cache eviction on product updates and stock reservations |
| 5.1 - Service discovery | Eureka server; all five business services register, with two product-service instances |
| 5.2 - Central configuration | Config Server uses the checked-in `config-repo/` folder; common Kafka/discovery settings and service database URLs are stored there |
| 5.3 - Client-side load balancing | Feign clients in order/cart look up product/order services by registered service name |

Step 5 tasks 4 to 6 are left for later: API Gateway routes, the custom request-ID filter, and publishing only the gateway port. The individual app ports remain published until that gateway work is added.

## Files at a glance

```text
ShopStream__Wick/
  docker-compose.yml            # starts the full local stack
  pom.xml                       # Maven parent and service list
  README.md                     # setup notes, API examples, and learning guide
  product-service/              # catalogue API, MySQL, Kafka events, Redis cache
  order-service/                # order API, MySQL, Kafka order status
  notification-service/         # pretend email log consumer
  search-service/               # Elasticsearch index and search endpoint
  cart-service/                 # Redis carts and checkout
  discovery-server/             # Eureka service registry
  config-server/                # Spring Cloud Config Server
  config-repo/                  # shared and per-service YAML settings
```
