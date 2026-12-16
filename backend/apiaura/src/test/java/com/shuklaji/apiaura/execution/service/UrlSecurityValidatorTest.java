package com.shuklaji.apiaura.execution.service;

import com.shuklaji.apiaura.common.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UrlSecurityValidatorTest {

    @Test
    void blocksNonHttpSchemesAndCloudMetadataInAllModes() {
        UrlSecurityValidator devValidator = new UrlSecurityValidator(true);

        assertThrows(BadRequestException.class, () -> devValidator.validate(URI.create("file:///etc/passwd")));
        assertThrows(BadRequestException.class, () -> devValidator.validate(URI.create("ftp://example.com/file")));
        assertThrows(BadRequestException.class, () -> devValidator.validate(URI.create("http://169.254.169.254/latest/meta-data/")));
        assertDoesNotThrow(() -> devValidator.validate(URI.create("http://localhost:8080/api/v1/health")));
    }

    @Test
    void blocksLocalAndPrivateAddressesWhenLocalDevelopmentDisabled() {
        UrlSecurityValidator prodValidator = new UrlSecurityValidator(false);

        assertThrows(BadRequestException.class, () -> prodValidator.validate(URI.create("http://localhost:8080/test")));
        assertThrows(BadRequestException.class, () -> prodValidator.validate(URI.create("http://127.0.0.1:8080/test")));
        assertThrows(BadRequestException.class, () -> prodValidator.validate(URI.create("http://10.0.0.1/internal")));
        assertThrows(BadRequestException.class, () -> prodValidator.validate(URI.create("http://192.168.1.10/admin")));
        assertThrows(BadRequestException.class, () -> prodValidator.validate(URI.create("http://[fc00::1]/secret")));
        assertThrows(BadRequestException.class, () -> prodValidator.validate(URI.create("http://[::1]:8080/test")));
        assertDoesNotThrow(() -> prodValidator.validate(URI.create("https://1.1.1.1/dns-query")));
    }
}
