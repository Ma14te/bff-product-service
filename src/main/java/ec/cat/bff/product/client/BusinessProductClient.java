package ec.cat.bff.product.client;

import ec.cat.bff.product.dto.ProductResponse;
import ec.cat.bff.product.exception.DownstreamClientException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
@Slf4j
public class BusinessProductClient {

    private final RestClient principalClient;
    private final RestClient replicateClient;

    public BusinessProductClient(
            @Qualifier("principalRestClient") RestClient principalClient,
            @Qualifier("replicateRestClient") RestClient replicateClient) {
        this.principalClient = principalClient;
        this.replicateClient = replicateClient;
    }

    // ==================== LECTURAS AL PRINCIPAL (Retry + CircuitBreaker) ====================

    @Retry(name = "businessServiceRetry")
    @CircuitBreaker(name = "principalReadCB")
    public List<ProductResponse> getAllFromPrincipal() {
        log.info("Llamando a PRINCIPAL -> GET /products");
        return executeGetAll(principalClient);
    }

    @Retry(name = "businessServiceRetry")
    @CircuitBreaker(name = "principalReadCB")
    public ProductResponse getByIdFromPrincipal(String id) {
        log.info("Llamando a PRINCIPAL -> GET /products/{}", id);
        return executeGetById(principalClient, id);
    }

    // ==================== LECTURAS A LA RÉPLICA (Solo Retry) ====================

    @Retry(name = "businessServiceRetry")
    public List<ProductResponse> getAllFromReplicate() {
        log.info("Llamando a RÉPLICA (fallback) -> GET /products");
        return executeGetAll(replicateClient);
    }

    @Retry(name = "businessServiceRetry")
    public ProductResponse getByIdFromReplicate(String id) {
        log.info("Llamando a RÉPLICA (fallback) -> GET /products/{}", id);
        return executeGetById(replicateClient, id);
    }

    // ==================== ESCRITURAS AL PRINCIPAL (Solo Retry) ====================

    @Retry(name = "businessServiceRetry")
    public ProductResponse createInPrincipal(ProductResponse product) {
        log.info("Llamando a PRINCIPAL -> POST /products (id={})", product.getId());
        return executeCreate(principalClient, product);
    }

    @Retry(name = "businessServiceRetry")
    public ProductResponse updateInPrincipal(String id, ProductResponse product) {
        log.info("Llamando a PRINCIPAL -> PUT /products/{}", id);
        return executeUpdate(principalClient, id, product);
    }

    @Retry(name = "businessServiceRetry")
    public void deleteInPrincipal(String id) {
        log.info("Llamando a PRINCIPAL -> DELETE /products/{}", id);
        executeDelete(principalClient, id);
    }

    // ==================== ESCRITURAS A LA RÉPLICA (Solo Retry) ====================

    @Retry(name = "businessServiceRetry")
    public ProductResponse createInReplicate(ProductResponse product) {
        log.info("Llamando a RÉPLICA -> POST /products (id={})", product.getId());
        return executeCreate(replicateClient, product);
    }

    @Retry(name = "businessServiceRetry")
    public ProductResponse updateInReplicate(String id, ProductResponse product) {
        log.info("Llamando a RÉPLICA -> PUT /products/{}", id);
        return executeUpdate(replicateClient, id, product);
    }

    @Retry(name = "businessServiceRetry")
    public void deleteInReplicate(String id) {
        log.info("Llamando a RÉPLICA -> DELETE /products/{}", id);
        executeDelete(replicateClient, id);
    }

    // ==================== MÉTODOS AUXILIARES DE EJECUCIÓN ====================

    private List<ProductResponse> executeGetAll(RestClient client) {
        return client.get()
                .uri("/products")
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new DownstreamClientException(res.getStatusCode().value(), "Error del cliente en GET /products");
                })
                .body(new ParameterizedTypeReference<>() {});
    }

    private ProductResponse executeGetById(RestClient client, String id) {
        return client.get()
                .uri("/products/{id}", id)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new DownstreamClientException(res.getStatusCode().value(), "Producto no encontrado: " + id);
                })
                .body(ProductResponse.class);
    }

    private ProductResponse executeCreate(RestClient client, ProductResponse product) {
        return client.post()
                .uri("/products")
                .contentType(MediaType.APPLICATION_JSON)
                .body(product)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new DownstreamClientException(res.getStatusCode().value(), "Error de validación o conflicto al crear producto");
                })
                .body(ProductResponse.class);
    }

    private ProductResponse executeUpdate(RestClient client, String id, ProductResponse product) {
        return client.put()
                .uri("/products/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .body(product)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new DownstreamClientException(res.getStatusCode().value(), "Error 4xx al actualizar producto: " + id);
                })
                .body(ProductResponse.class);
    }

    private void executeDelete(RestClient client, String id) {
        client.delete()
                .uri("/products/{id}", id)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new DownstreamClientException(res.getStatusCode().value(), "Producto no encontrado para eliminar: " + id);
                })
                .toBodilessEntity();
    }
}
