# ShopStream - CS2 skin shop

This is a small Spring Boot microservices project for a fictional Counter-Strike 2 skin shop. It is being built in stages from the semester project brief. This folder contains Steps 1 to 4 only.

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

Kafka carries order, inventory, and product events between services. MySQL, Kafka, Elasticsearch, and Redis are only reachable inside the Compose network; the five application ports above are published for local use. Service URLs inside containers use Compose service names such as `http://product-service:8081`, not `localhost`.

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

Step 5 is deliberately still for later: Eureka discovery, Spring Cloud Config, Feign clients, the API gateway, request-ID filter, and switching host access to the gateway only have not been added. The internal service URLs are environment variables so they can be changed as part of that later step.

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
```
The local folder is already connected to `Wicked-Goth/ShopStream` on the `main` branch. After making these changes, open PowerShell in this folder and paste these commands to create a new commit and push it:

```powershell
git add .
git commit -m "couple confusions resolved"
git push origin main
```

The commit is local until the push succeeds. If GitHub asks you to sign in, complete its normal Git credential prompt.
