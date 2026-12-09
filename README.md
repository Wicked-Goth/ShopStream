# ShopStream - CS2 skin shop

ShopStream is a small Spring Boot project for a made-up Counter-Strike 2 skin shop. It is a learning project: there is no Steam integration, real item trading, payment processing, or email provider. All product prices and stock counts are demo data.

The system has five business services (products, orders, carts, search, and notifications) plus three infrastructure services (Eureka, Config Server, and API Gateway). The services run in Docker Compose and communicate over the private Compose network.

## Run it

1. Start Docker Desktop and wait for its engine to be ready.
2. Open PowerShell in this project folder.
3. Start the project in the background:

```powershell
docker compose up --build -d
```

The first build may take several minutes while Docker downloads Java libraries and base images. See whether everything started with:

```powershell
docker compose ps
```

Follow the logs:

```powershell
docker compose logs -f
```

Press `Ctrl+C` to stop following logs; this does not stop the containers. Stop the project with:

```powershell
docker compose down
```

The named volumes preserve the two databases, Redis data, and Elasticsearch index when containers stop. `docker compose down -v` deletes those saved demo records too, so use it only when you want a clean reset.

Only the gateway is published to the host, at **http://localhost:8080**. All databases, Kafka, Redis, Elasticsearch, Eureka, Config Server, and the individual business services are reachable only inside the Compose network. This is intentional for Step 5.6.

Compose includes safe-to-share development password defaults so it starts without setup. To use different local values, copy `.env.example` to `.env` and edit it. `.env` is ignored by Git. These defaults are for a local classroom demo, not a deployed system.

## Try the APIs

All requests below go through the gateway. The gateway removes the first `/api` path segment before forwarding a request to the selected service.

List CS2 skins:

```powershell
Invoke-RestMethod http://localhost:8080/api/products
```

Read one skin:

```powershell
Invoke-RestMethod http://localhost:8080/api/products/1
```

Create a product (the fields are `name`, `description`, `category`, `price`, and `stock`):

```powershell
$skin = @{
  name = 'AK-47 | Slate'
  description = 'A dark finish for the demo catalog'
  category = 'Rifles'
  price = 18.50
  stock = 12
} | ConvertTo-Json

Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/products `
  -ContentType 'application/json' -Body $skin
```

Search by text with optional category and price bounds. `page` starts at zero:

```powershell
Invoke-RestMethod 'http://localhost:8080/api/search?text=knife&category=Knives&minPrice=100&maxPrice=500&page=0&size=12'
```

Add product 1 to a cart for a sample user ID, then view the cart:

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/carts/demo-user/items `
  -ContentType 'application/json' -Body '{"productId":1,"quantity":1}'

Invoke-RestMethod http://localhost:8080/api/carts/demo-user
```

Checkout the cart:

```powershell
$order = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/carts/demo-user/checkout
$order
```

Checkout returns an order ID and initial `PENDING` status. Save its `id` property, then ask for the order again until Kafka changes its status:

```powershell
$orderId = $order.id
$finalOrder = $null

for ($attempt = 1; $attempt -le 15; $attempt++) {
  $finalOrder = Invoke-RestMethod -Uri "http://localhost:8080/api/orders/$orderId"
  if ($finalOrder.status -ne 'PENDING') { break }
  Start-Sleep -Milliseconds 700
}

$finalOrder | Format-List id,status,total,rejectionReason
```

If copying the ID manually, use `Invoke-RestMethod -Uri 'http://localhost:8080/api/orders/PASTE_ORDER_ID_HERE'` and replace `PASTE_ORDER_ID_HERE` with the ID printed by checkout. In normal use, keep `$orderId = $order.id`; that way you do not have to copy the ID by hand. If the loop ends while the status is still `PENDING`, run the GET command again after a short wait.

The product service checks and reserves stock asynchronously through Kafka. The order later becomes `CONFIRMED` or `REJECTED`; search indexing is also asynchronous, so a short delay after product changes is normal. The notification service prints a pretend email line for final order statuses.

### Main API routes

| Gateway route | What it does |
| --- | --- |
| `GET /api/products` | List the catalog |
| `GET /api/products/{id}` | Read one product (cached in Redis) |
| `POST /api/products` | Create a product |
| `PUT /api/products/{id}` | Replace a product's details |
| `DELETE /api/products/{id}` | Delete a product |
| `POST /api/orders` | Start an order from product IDs and quantities |
| `GET /api/orders/{id}` | Read order and current status |
| `GET /api/carts/{userId}` | Read a cart |
| `POST /api/carts/{userId}/items` | Add a product to a cart |
| `PUT /api/carts/{userId}/items/{productId}` | Set a cart item's quantity |
| `DELETE /api/carts/{userId}/items/{productId}` | Remove an item |
| `DELETE /api/carts/{userId}` | Empty the cart |
| `POST /api/carts/{userId}/checkout` | Send cart items to the order service |
| `GET /api/search` | Search by text, category, price, and page |

An order request has this JSON shape:

```json
{
  "items": [
    {"productId": 1, "quantity": 1},
    {"productId": 2, "quantity": 2}
  ]
}
```

### Copy-paste PowerShell commands

Run these in PowerShell while Docker Compose is running. Set the base URL once:

```powershell
$base = 'http://localhost:8080/api'
```

#### Products

```powershell
# List all products
Invoke-RestMethod -Uri "$base/products"

# Get product 1
Invoke-RestMethod -Uri "$base/products/1"

# Create a product and save its generated ID
$newSkin = @{
  name = 'AK-47 | Slate'
  description = 'A dark finish added from PowerShell'
  category = 'Rifles'
  price = 18.50
  stock = 12
} | ConvertTo-Json

$createdSkin = Invoke-RestMethod -Method Post -Uri "$base/products" `
  -ContentType 'application/json' -Body $newSkin
$createdSkin
$productId = $createdSkin.id

# Replace the details of that product (PUT sends all five product fields)
$updatedSkin = @{
  name = 'AK-47 | Slate'
  description = 'Updated description from PowerShell'
  category = 'Rifles'
  price = 20.00
  stock = 10
} | ConvertTo-Json

Invoke-RestMethod -Method Put -Uri "$base/products/$productId" `
  -ContentType 'application/json' -Body $updatedSkin

# Delete the product you created above; DELETE returns no response body
Invoke-RestMethod -Method Delete -Uri "$base/products/$productId"
```

#### Orders

This creates an order directly, without using a cart. Order creation is asynchronous: poll the order ID until its status is no longer `PENDING`.

```powershell
$orderRequest = @{
  items = @(
    @{ productId = 1; quantity = 1 }
  )
} | ConvertTo-Json -Depth 5

$order = Invoke-RestMethod -Method Post -Uri "$base/orders" `
  -ContentType 'application/json' -Body $orderRequest
$order | Format-List id,status,total
$orderId = $order.id

# Get the order and wait briefly for Kafka to confirm or reject it
for ($attempt = 1; $attempt -le 15; $attempt++) {
  $finalOrder = Invoke-RestMethod -Uri "$base/orders/$orderId"
  if ($finalOrder.status -ne 'PENDING') { break }
  Start-Sleep -Milliseconds 700
}
$finalOrder | Format-List id,status,total,rejectionReason,items
```

To look up a particular ID manually, put it at the end of the URL. For example, replace the sample ID with the `id` printed by your POST command:

```powershell
Invoke-RestMethod -Uri 'http://localhost:8080/api/orders/PASTE_ORDER_ID_HERE'
```

#### Carts and checkout

Use a user ID to identify a cart. Adding the same product again increases its quantity.

```powershell
$userId = 'demo-' + [guid]::NewGuid().ToString('N')

# Get the cart (a new cart is returned empty)
Invoke-RestMethod -Uri "$base/carts/$userId"

# Add product 1, quantity 1
$addItem = @{ productId = 1; quantity = 1 } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "$base/carts/$userId/items" `
  -ContentType 'application/json' -Body $addItem

# Change product 1 quantity to 2
$quantity = @{ quantity = 2 } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "$base/carts/$userId/items/1" `
  -ContentType 'application/json' -Body $quantity

# Remove product 1 from this cart
Invoke-RestMethod -Method Delete -Uri "$base/carts/$userId/items/1"

# Add it again so the checkout example has an item
Invoke-RestMethod -Method Post -Uri "$base/carts/$userId/items" `
  -ContentType 'application/json' -Body $addItem

# Checkout: save the response because it contains the order ID
$checkoutOrder = Invoke-RestMethod -Method Post -Uri "$base/carts/$userId/checkout"
$checkoutOrder | Format-List id,status,total
$orderId = $checkoutOrder.id

# Poll for the final order status
for ($attempt = 1; $attempt -le 15; $attempt++) {
  $finalOrder = Invoke-RestMethod -Uri "$base/orders/$orderId"
  if ($finalOrder.status -ne 'PENDING') { break }
  Start-Sleep -Milliseconds 700
}
$finalOrder | Format-List id,status,total,rejectionReason,items

# Empty a cart (this user’s cart was already cleared after accepted checkout)
Invoke-RestMethod -Method Delete -Uri "$base/carts/$userId"
```

You can also update any cart item’s quantity directly with `PUT /api/carts/{userId}/items/{productId}`. The JSON body must contain a positive `quantity`. A successful checkout clears the cart once the order service accepts the order; the order’s stock decision arrives afterward.

#### Search

The query options are optional. `page` starts at zero; `size` must be between 1 and 50.

```powershell
Invoke-RestMethod -Uri "$base/search?text=knife&category=Knives&minPrice=100&maxPrice=500&page=0&size=12"
```

## Follow a request in the logs

The gateway generates an `X-Request-Id` for each incoming HTTP request, sends it to the service, and includes it in the response header. Business services log the same ID when they receive the request. The Feign clients in cart and order also forward it on their synchronous service-to-service HTTP calls.

For example, after running a request, search the logs for the returned header value:

```powershell
docker compose logs --since 2m api-gateway cart-service order-service product-service
```

The ID helps connect HTTP log lines. Kafka events happen asynchronously and do not currently carry that request ID.

## How the code fits together

### Project and container files

- `pom.xml` is the Maven parent. It sets Java and Spring versions, imports the Spring Cloud version catalog, and lists each application module.
- Each service `pom.xml` lists that app's Spring libraries. Maven builds a runnable JAR for each service.
- The service `Dockerfile`s use a Maven build stage to compile the app, then copy only its JAR into a smaller Java runtime image.
- `docker-compose.yml` runs all containers, gives them service-name DNS on a private network, waits for data stores' health checks before starting dependent apps, and saves data in named volumes. Only `api-gateway` maps a port to Windows.
- `.env.example` has optional local database and Redis passwords. Do not commit a personal `.env` file.
- `.dockerignore` keeps Git metadata, local build output, editor settings, `.env`, and the assignment PDF out of container build contexts.

### Common Spring Cloud pieces

- `discovery-server` runs Eureka. The five business services, Config Server, and API Gateway register by their application names. There are two product-service containers, so Feign and gateway `lb://` routes can choose between them.
- `config-server` runs Spring Cloud Config in native-file mode and serves the checked-in YAML files from `config-repo/`.
- `config-repo/application.yml` stores values shared by apps, including Kafka's Compose hostname, Eureka's URL, and topic names. Service-specific YAML files hold each app's database URL, Redis/search settings, and Kafka consumer group. Passwords remain environment variables.
- `api-gateway/src/main/resources/application.yml` maps `/api/products/**`, `/api/orders/**`, `/api/carts/**`, and `/api/search/**` to Eureka service names using `lb://`. `StripPrefix=1` removes `/api`, leaving the controller paths that the business apps already serve.
- `api-gateway/.../RequestIdFilter.java` is a global reactive gateway filter. It creates a UUID, adds `X-Request-Id` to the forwarded request and client response, and logs the ID with method and path.
- Each business service's `RequestIdLoggingFilter.java` logs the request ID it received. The two `RequestIdFeignConfig.java` files carry the current ID into calls made by cart and order Feign clients.

### Business services

#### `product-service`

- `ProductApplication.java` starts the Spring app; `ProductController.java` maps the product REST routes and validates incoming data.
- `Product.java` is the MySQL entity. `ProductRepository.java` is the Spring Data JPA database interface.
- `ProductRequest.java` describes and validates create/update JSON. `ProductService.java` contains the catalogue, cache, event-publishing, and stock-reservation logic.
- `ProductTopics.java` creates the three Kafka topics with three partitions each. `KafkaTopics.java` reads the topic names from central configuration.
- `OrderPlacedListener.java` handles incoming order events and reserves stock inside a database transaction. `ProcessedOrder.java` and `ProcessedOrderRepository.java` remember processed order IDs so a duplicate event does not reserve stock twice.
- `SampleProducts.java` adds example skins only when the catalog database is empty. Only the primary product container seeds; the second instance is configured not to seed.
- `StatusController.java` supplies an internal `/status` route. It is not published directly to the host after Step 5.6.

#### `order-service`

- `OrderApplication.java` starts the app and enables Feign clients.
- `OrderController.java` maps order creation and lookup. `OrderRequest.java` validates the list of products and quantities.
- `OrderEntity.java`, `OrderItem.java`, `OrderStatus.java`, and `OrderRepository.java` describe and store order data in the separate orders MySQL database.
- `ProductClient.java` is a Feign interface for looking up product information by Eureka name, rather than a hard-coded container URL.
- `OrderService.java` looks up current prices, saves the order as `PENDING`, and publishes `OrderPlaced`. `InventoryListener.java` later receives the stock result and saves the final status.
- `RequestIdFeignConfig.java` forwards the incoming ID on calls to product-service. `StatusController.java` supplies an internal status route.

#### `cart-service`

- `CartApplication.java` starts the app and enables Feign clients. `CartController.java` maps the cart routes.
- `Cart.java` is the Redis cart record keyed by user ID and has the seven-day `@TimeToLive`. `CartLine.java` stores product IDs and quantities. `CartRepository.java` is the Redis repository.
- `CartRequests.java` validates add/change quantity JSON. `CartService.java` manages cart edits and checkout.
- `ProductClient.java` verifies a product using Eureka. `OrderClient.java` sends checkout to order-service. The cart is removed only after the order service accepts the request.
- `RequestIdFeignConfig.java` forwards the request ID through those calls. `StatusController.java` supplies an internal status route.

#### `search-service`

- `SearchApplication.java` starts the app. `SearchController.java` combines the text, category, price, and paging options into an Elasticsearch query.
- `ProductDocument.java` describes the `products` index and explicit field types. `ProductSearchRepository.java` provides Spring Data Elasticsearch access.
- `ProductEventListener.java` listens to product events and adds, updates, or removes index documents. This is why search results can lag a product edit briefly.
- `StatusController.java` supplies an internal status route.

#### `notification-service`

- `NotificationApplication.java` starts a Kafka-only app with no database.
- `OrderNotificationListener.java` listens for final order events and writes one pretend email message to the service log; it does not send actual email.
- `StatusController.java` supplies an internal status route.

### Event flow

Kafka has three three-partition topics, configured by the product-service topic configuration:

1. The order service looks up prices using Feign, saves a pending order, and sends `OrderPlaced` to `order-events`, keyed by order ID.
2. Product-service receives the event, checks stock once per order, and sends `StockReserved` or `StockRejected` to `inventory-events`, also keyed by order ID.
3. Order-service consumes the result and changes the order to `CONFIRMED` or `REJECTED`. It publishes that final order event to `order-events`.
4. Notification-service logs the final event. Separately, product-service publishes product create/update/delete messages to `product-events`, which search-service uses to update Elasticsearch.

Using the same key keeps messages for a given order or product on one Kafka partition and in order within that partition.

## Important notes and troubleshooting

- The only host entry point is port 8080. Call the `/api/...` routes above; container ports such as 8081 and 8082 are private to Docker.
- Startup order can take a minute. Config clients retry while Config Server starts, and the compose health checks wait for MySQL, Kafka, Redis, and Elasticsearch. If an app exits during a first start, inspect `docker compose logs <service>` and try `docker compose up -d` again after the dependencies are healthy.
- If port 8080 is already in use, change the left side of `"8080:8080"` in Compose. Keep the right side at 8080 unless you also change the gateway's `SERVER_PORT`.
- Product changes reach Elasticsearch through Kafka, so wait briefly before expecting a new search result.
- The `/status` endpoints are basic process checks, not full dependency health checks.
- This demo has no authentication or authorization and should not be exposed to the public internet.

## Assignment coverage

The implementation covers Steps 1–4 and all six Step 5 tasks from the project brief: Eureka discovery with two product instances; centralized config; Feign load balancing; Gateway routes; the request-ID global filter; and publishing only the Gateway port to the host.

## Folder map

```text
ShopStream__Wick/
  api-gateway/       # gateway routes and global request-ID filter
  cart-service/      # Redis carts and checkout
  config-repo/       # shared and service-specific YAML
  config-server/     # serves config-repo files
  discovery-server/  # Eureka registry
  notification-service/
  order-service/
  product-service/
  search-service/
  docker-compose.yml # full local infrastructure and applications
  pom.xml            # Maven parent and module list
```
