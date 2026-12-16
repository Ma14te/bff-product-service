# bff-product-service

BFF del catálogo de productos. Es la única puerta de entrada del cliente: valida los datos, genera el `id` (UUID), escribe en los dos servicios de negocio y aplica timeout, reintentos y circuit breaker. No tiene base de datos.

## Servicios

| Servicio | Puerto | Función |
|---|---|---|
| bff-product-service | 8080 | Entrada del cliente (`/api/products`) |
| [bl-product-service](https://github.com/Ma14te/bl-product-service) | 8081 | Servicio principal, con su propia H2 |
| [bl-product-service-replicate](https://github.com/Ma14te/bl-product-service-replicate) | 8082 | Réplica, con su propia H2 |

## Requisitos

- JDK 17 y JDK 25
- Gradle, incluido con `gradlew`

## Cómo levantar los tres servicios

Clonar los tres repositorios y abrir una terminal en cada uno. Se levantan en este orden, esperando a que cada uno muestre `Started` antes de seguir:

1. `bl-product-service` (8081)
2. `bl-product-service-replicate` (8082)
3. `bff-product-service` (8080)

En cada terminal, en Windows:

```powershell
.\gradlew.bat bootRun
```

En Linux o Mac:

```bash
./gradlew bootRun
```

Para comprobar que todo funciona: `http://localhost:8080/api/products`

## Endpoints

| Método | Ruta | Códigos |
|---|---|---|
| POST | `/api/products` | 201, 400, 503 |
| GET | `/api/products` | 200, 503 |
| GET | `/api/products/{id}` | 200, 404, 503 |
| PUT | `/api/products/{id}` | 200, 400, 404, 503 |
| DELETE | `/api/products/{id}` | 204, 404, 503 |

Las lecturas incluyen la cabecera `X-Data-Source`, con valor `principal` o `replica`.

## Escrituras y lecturas

- **Escrituras:** primero en el principal y después en la réplica. Si la réplica falla, se deshace el cambio en el principal y se responde 503.
- **Lecturas:** solo del principal. Si falla o el circuito está abierto, se lee de la réplica. Un 404 no se considera falla.

## Resiliencia

| Mecanismo | Configuración |
|---|---|
| Timeout | 2 segundos por intento |
| Reintentos | 3 intentos en total, con 500 ms de espera. Nunca ante un 4xx |
| Circuit breaker | Ventana de 10 llamadas, mínimo 5, se abre con 50 % de fallas, 10 s abierto y 3 llamadas de prueba |

Estado del circuito: `http://localhost:8080/actuator/circuitbreakers`

## Probar el timeout

Levantar el servicio principal con un retardo de 3 segundos:

```powershell
.\gradlew.bat bootRun --args="--app.delay-ms=3000"
```

## Documentación

La carpeta `docs/` contiene los diagramas, los ADR y la colección de Postman.