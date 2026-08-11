package com.rajeshkawali.exception;

/**
 * A document was received but could not be parsed (corrupt file, unexpected internal
 * structure, ...). Distinct from {@link AiServiceException}: this is a problem with the
 * input, not with an upstream AI provider.
 */
public class DocumentProcessingException extends RuntimeException {

    public DocumentProcessingException(String message, Throwable cause) {
        super(message, cause);
    }
}
