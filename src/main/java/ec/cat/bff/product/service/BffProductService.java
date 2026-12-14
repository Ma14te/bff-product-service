package ec.cat.bff.product.service;

import ec.cat.bff.product.client.BusinessProductClient;
import ec.cat.bff.product.dto.ProductRequest;
import ec.cat.bff.product.dto.ProductResponse;
import ec.cat.bff.product.exception.DownstreamClientException;
import ec.cat.bff.product.exception.ServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BffProductService {

    private final BusinessProductClient client;

    public record ReadResult<T>(T data, String source) {}

    // ==================== LECTURAS (3.2) ====================

    public ReadResult<List<ProductResponse>> getAllProducts() {
        try {
            List<ProductResponse> list = client.getAllFromPrincipal();
            return new ReadResult<>(list, "principal");
        } catch (DownstreamClientException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Fallo al leer lista desde PRINCIPAL ({}). Conmutando a RÉPLICA...", e.getClass().getSimpleName());
            try {
                List<ProductResponse> list = client.getAllFromReplicate();
                return new ReadResult<>(list, "replica");
            } catch (Exception exReplica) {
                log.error("Fallo también al leer lista desde RÉPLICA", exReplica);
                throw new ServiceUnavailableException("Ni el servicio principal ni la réplica están disponibles");
            }
        }
    }

    public ReadResult<ProductResponse> getProductById(String id) {
        try {
            ProductResponse product = client.getByIdFromPrincipal(id);
            return new ReadResult<>(product, "principal");
        } catch (DownstreamClientException e) {
            log.info("Respuesta {} del PRINCIPAL para id={}, devolviendo sin ir a réplica", e.getStatusCode(), id);
            throw e;
        } catch (Exception e) {
            log.warn("Fallo al obtener id={} desde PRINCIPAL ({}). Conmutando a RÉPLICA...", id, e.getClass().getSimpleName());
            try {
                ProductResponse product = client.getByIdFromReplicate(id);
                return new ReadResult<>(product, "replica");
            } catch (DownstreamClientException exReplica4xx) {
                throw exReplica4xx;
            } catch (Exception exReplica) {
                log.error("Fallo también al obtener id={} desde RÉPLICA", id, exReplica);
                throw new ServiceUnavailableException("Ni el servicio principal ni la réplica están disponibles");
            }
        }
    }

    // ==================== CREAR CON COMPENSACIÓN (3.1) ====================

    public ProductResponse createProduct(ProductRequest request) {
        String generatedId = UUID.randomUUID().toString();
        ProductResponse payload = ProductResponse.builder()
                .id(generatedId)
                .nombre(request.getNombre())
                .descripcion(request.getDescripcion())
                .precio(request.getPrecio())
                .stock(request.getStock())
                .build();

        ProductResponse createdInPrincipal;
        try {
            createdInPrincipal = client.createInPrincipal(payload);
        } catch (DownstreamClientException e) {
            throw e;
        } catch (Exception e) {
            log.error("Fallo al crear producto id={} en PRINCIPAL. No se llama a la réplica.", generatedId);
            throw new ServiceUnavailableException("El servicio principal no está disponible para crear el producto");
        }

        try {
            client.createInReplicate(payload);
            return createdInPrincipal;
        } catch (Exception e) {
            log.warn("Fallo al crear producto id={} en RÉPLICA tras reintentos. Ejecutando compensación (deshacer) en PRINCIPAL...", generatedId);
            compensateCreate(generatedId);
            throw new ServiceUnavailableException("No se pudo replicar el producto; la operación se revirtió");
        }
    }

    private void compensateCreate(String id) {
        try {
            client.deleteInPrincipal(id);
            log.info("Compensación exitosa: producto id={} eliminado del PRINCIPAL", id);
        } catch (Exception exUndo) {
            log.error("INCONSISTENCIA: No se pudo deshacer la creación del producto id={} en el PRINCIPAL", id, exUndo);
        }
    }

    // ==================== ACTUALIZAR CON COMPENSACIÓN (3.1) ====================

    public ProductResponse updateProduct(String id, ProductRequest request) {
        ProductResponse previousState;
        try {
            previousState = client.getByIdFromPrincipal(id);
        } catch (DownstreamClientException e) {
            throw e;
        } catch (Exception e) {
            log.error("Fallo al leer estado previo de id={} en PRINCIPAL antes de actualizar", id);
            throw new ServiceUnavailableException("El servicio principal no está disponible");
        }

        ProductResponse updatedPayload = ProductResponse.builder()
                .id(id)
                .nombre(request.getNombre())
                .descripcion(request.getDescripcion())
                .precio(request.getPrecio())
                .stock(request.getStock())
                .build();

        ProductResponse updatedInPrincipal;
        try {
            updatedInPrincipal = client.updateInPrincipal(id, updatedPayload);
        } catch (DownstreamClientException e) {
            throw e;
        } catch (Exception e) {
            log.error("Fallo al actualizar id={} en PRINCIPAL. No se llama a la réplica.", id);
            throw new ServiceUnavailableException("El servicio principal no está disponible para actualizar");
        }

        try {
            client.updateInReplicate(id, updatedPayload);
            return updatedInPrincipal;
        } catch (Exception e) {
            log.warn("Fallo al actualizar id={} en RÉPLICA tras reintentos. Restaurando valores anteriores en PRINCIPAL...", id);
            compensateUpdate(id, previousState);
            throw new ServiceUnavailableException("No se pudo replicar la actualización; la operación se revirtió");
        }
    }

    private void compensateUpdate(String id, ProductResponse previousState) {
        try {
            client.updateInPrincipal(id, previousState);
            log.info("Compensación exitosa: valores anteriores restaurados para id={} en el PRINCIPAL", id);
        } catch (Exception exUndo) {
            log.error("INCONSISTENCIA: No se pudo restaurar el estado previo del producto id={} en el PRINCIPAL", id, exUndo);
        }
    }

    // ==================== ELIMINAR CON COMPENSACIÓN (3.1) ====================

    public void deleteProduct(String id) {
        ProductResponse previousState;
        try {
            previousState = client.getByIdFromPrincipal(id);
        } catch (DownstreamClientException e) {
            throw e;
        } catch (Exception e) {
            log.error("Fallo al leer estado previo de id={} en PRINCIPAL antes de eliminar", id);
            throw new ServiceUnavailableException("El servicio principal no está disponible");
        }

        try {
            client.deleteInPrincipal(id);
        } catch (DownstreamClientException e) {
            throw e;
        } catch (Exception e) {
            log.error("Fallo al eliminar id={} en PRINCIPAL. No se llama a la réplica.", id);
            throw new ServiceUnavailableException("El servicio principal no está disponible para eliminar");
        }

        try {
            client.deleteInReplicate(id);
        } catch (Exception e) {
            log.warn("Fallo al eliminar id={} en RÉPLICA tras reintentos. Recreando producto en PRINCIPAL...", id);
            compensateDelete(previousState);
            throw new ServiceUnavailableException("No se pudo replicar la eliminación; la operación se revirtió");
        }
    }

    private void compensateDelete(ProductResponse previousState) {
        try {
            client.createInPrincipal(previousState);
            log.info("Compensación exitosa: producto id={} recreado en el PRINCIPAL", previousState.getId());
        } catch (Exception exUndo) {
            log.error("INCONSISTENCIA: No se pudo recrear el producto id={} en el PRINCIPAL tras fallo en réplica", previousState.getId(), exUndo);
        }
    }
}