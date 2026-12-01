package com.smartxerox.payment.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class WebhookSignatureVerifierTest {
    @Autowired WebhookSignatureVerifier verifier;
    @Test void validSignatureIsAccepted() {
        String body = "{\"eventId\":\"evt-1\"}";
        assertTrue(verifier.verify(body, verifier.sign(body)));
    }
    @Test void invalidSignatureAndModifiedPayloadAreRejected() {
        String body = "{\"eventId\":\"evt-1\"}";
        assertFalse(verifier.verify(body, "bad-signature"));
        assertFalse(verifier.verify(body + " ", verifier.sign(body)));
    }
}
