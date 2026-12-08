package ee.openeid.siga.auth.filter.hmac;

import ee.openeid.siga.auth.properties.SecurityConfigurationProperties;
import ee.openeid.siga.common.event.SigaEventLogger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import static ee.openeid.siga.auth.filter.hmac.HmacHeader.X_AUTHORIZATION_SERVICE_UUID;
import static ee.openeid.siga.auth.filter.hmac.HmacHeader.X_AUTHORIZATION_SIGNATURE;
import static ee.openeid.siga.auth.filter.hmac.HmacHeader.X_AUTHORIZATION_TIMESTAMP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class HmacAuthenticationFilterTest {

    private static final String CONTAINER_PATH = "/hashcodecontainers/550e8400-e29b-41d4-a716-446655440000";

    @Mock
    private SigaEventLogger sigaEventLogger;
    @Mock
    private AuthenticationManager authenticationManager;

    private HmacAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        SecurityConfigurationProperties properties = new SecurityConfigurationProperties();
        properties.getHmac().setExpiration(-1L);
        properties.getHmac().setClockSkew(0L);
        filter = new HmacAuthenticationFilter(sigaEventLogger, request -> true, properties);
        filter.setAuthenticationManager(authenticationManager);
    }

    // The file name is percent-encoded as UTF-8 (RFC 3986), whatever the JVM's default charset is.
    // On Java 17 without a UTF-8 locale the default charset is US-ASCII, which turned every
    // non-ASCII character into "%3F" and made the signature check fail.
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // ASCII file name
            "/datafiles/test.txt | /datafiles/test.txt",
            // non-ASCII file name, fully percent-encoded by the client
            "/datafiles/S%20%21%C2%A4%26%28%29%3D%2B-%2C%40%C2%A3%24%E2%82%AC.txt | /datafiles/S%20%21%C2%A4%26%28%29%3D%2B-%2C%40%C2%A3%24%E2%82%AC.txt",
            // non-ASCII file name, with only the characters illegal in a path segment percent-encoded
            "/datafiles/S%20!%C2%A4&()=+-,@%C2%A3$%E2%82%AC.txt | /datafiles/S%20%21%C2%A4%26%28%29%3D%2B-%2C%40%C2%A3%24%E2%82%AC.txt",
            // non-ASCII letters
            "/datafiles/%C3%B5%C3%A4%C3%B6%C3%BC%C5%A1%C5%BE.txt | /datafiles/%C3%B5%C3%A4%C3%B6%C3%BC%C5%A1%C5%BE.txt"
    })
    void attemptAuthentication_WhenDeletingDataFile_FileNameIsPercentEncodedAsUtf8(String requestPath, String expectedPath) throws Exception {
        MockHttpServletRequest request = deleteRequest(CONTAINER_PATH + requestPath);

        filter.attemptAuthentication(request, new MockHttpServletResponse());

        assertEquals(CONTAINER_PATH + expectedPath, capturedHmacSignature().getUri());
    }

    private static MockHttpServletRequest deleteRequest(String requestUri) {
        MockHttpServletRequest request = new MockHttpServletRequest("DELETE", requestUri);
        request.addHeader(X_AUTHORIZATION_TIMESTAMP.getValue(), "1700000000");
        request.addHeader(X_AUTHORIZATION_SERVICE_UUID.getValue(), "a7fd7728-a3ea-4975-bfab-f240a67e894f");
        request.addHeader(X_AUTHORIZATION_SIGNATURE.getValue(), "00");
        return request;
    }

    private HmacSignature capturedHmacSignature() {
        ArgumentCaptor<UsernamePasswordAuthenticationToken> captor = ArgumentCaptor.forClass(UsernamePasswordAuthenticationToken.class);
        verify(authenticationManager).authenticate(captor.capture());
        return (HmacSignature) captor.getValue().getCredentials();
    }
}
