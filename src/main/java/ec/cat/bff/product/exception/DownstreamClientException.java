package ec.cat.bff.product.exception;

import lombok.Getter;

@Getter
public class DownstreamClientException extends RuntimeException {
    private final int statusCode;

    public DownstreamClientException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }
}