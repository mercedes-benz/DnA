package com.daimler.data.application.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import com.daimler.data.dto.fabric.NetworkConnectionResponseDto;

class FabricWorkspaceClientTest {
	private static final String FABRIC_URL = "https://fabric.example/v1";
	private static final String CONNECTIONS_URL = FABRIC_URL + "/connections";
	private static final String STORAGE_URL = "https://account.dfs.core.windows.net/container";
	private static final String MATCHING_PAGE = """
			{"value":[{"id":"connection-id","displayName":"ada_central_account_container"}]}
			""";

	private final FabricWorkspaceClient client = spy(new FabricWorkspaceClient());
	private MockRestServiceServer server;

	@BeforeEach
	void setUp() {
		RestTemplate restTemplate = new RestTemplate();
		server = MockRestServiceServer.bindTo(restTemplate).build();
		ReflectionTestUtils.setField(client, "proxyRestTemplate", restTemplate);
		ReflectionTestUtils.setField(client, "fabricBaseUrl", FABRIC_URL);
		doReturn("FAKE-TOKEN").when(client).getToken();
		server.expect(requestTo(CONNECTIONS_URL)).andExpect(method(HttpMethod.POST))
				.andRespond(withStatus(HttpStatus.CONFLICT));
	}

	@Test
	void recoversExistingConnectionFromFirstPageAfterConflict() {
		expectPage(CONNECTIONS_URL, MATCHING_PAGE);

		assertExistingConnection(client.createNetworkConnectionName(STORAGE_URL));
		server.verify();
	}

	@Test
	void recoversExistingConnectionFromSecondPageAfterConflict() {
		expectPage(CONNECTIONS_URL, """
				{"value":[{"id":"other-id","displayName":"other"}],"continuationToken":"a+b/="}
				""");
		expectPage(CONNECTIONS_URL + "?continuationToken=a%2Bb%2F%3D", MATCHING_PAGE);

		assertExistingConnection(client.createNetworkConnectionName(STORAGE_URL));
		server.verify();
	}

	@Test
	void preservesConflictWhenNoConnectionMatches() {
		expectPage(CONNECTIONS_URL, """
				{"value":[{"id":"other-id","displayName":"other"}],"continuationToken":""}
				""");

		RuntimeException exception = assertThrows(RuntimeException.class,
				() -> client.createNetworkConnectionName(STORAGE_URL));

		assertInstanceOf(HttpClientErrorException.Conflict.class, exception.getCause());
		server.verify();
	}

	private void expectPage(String url, String json) {
		server.expect(requestTo(url))
				.andExpect(method(HttpMethod.GET))
				.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer FAKE-TOKEN"))
				.andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
	}

	private void assertExistingConnection(NetworkConnectionResponseDto connection) {
		assertEquals("connection-id", connection.getId());
		assertEquals("ada_central_account_container", connection.getDisplayName());
		assertTrue(connection.isExisting());
	}
}
