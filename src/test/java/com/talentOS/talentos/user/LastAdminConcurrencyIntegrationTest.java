package com.talentOS.talentos.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.talentOS.talentos.support.AuthTestClient;
import com.talentOS.talentos.support.AuthTestClient.Session;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/**
 * Two ORG_ADMINs demote EACH OTHER at the same instant. Without the organization row lock both
 * transactions could count "2 admins" and both succeed, leaving the tenant with no admin.
 * With the lock, exactly one demotion wins and the other gets 422, every time.
 *
 * <p>Honest limitation: a passing run cannot prove the race would happen without the lock (thread
 * timing varies), but it does guarantee the invariant holds whenever the requests DO overlap.
 * Repeated to raise the chance of real overlap. Not @Transactional: needs two real, concurrent transactions.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LastAdminConcurrencyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @RepeatedTest(5)
    void simultaneousMutualDemotionLeavesExactlyOneAdmin() throws Exception {
        AuthTestClient auth = new AuthTestClient(mockMvc);
        String id = AuthTestClient.unique();
        Session alice = auth.register("Race " + id, "alice-" + id + "@race.com");
        String bobEmail = "bob-" + id + "@race.com";
        String bobId = JsonPath.read(mockMvc.perform(post("/api/v1/users").header(HttpHeaders.AUTHORIZATION, alice.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email": "%s", "firstName": "Bob", "lastName": "B", "role": "ORG_ADMIN", "password": "%s"}
                                """.formatted(bobEmail, AuthTestClient.PASSWORD)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        auth.verifyEmail(bobEmail);
        Session bob = auth.login(bobEmail, AuthTestClient.PASSWORD);
        String aliceId = JsonPath.read(mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, alice.bearer()))
                .andReturn().getResponse().getContentAsString(), "$.id");

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> aliceDemotesBob = pool.submit(demote(alice, bobId, startGate));
            Future<Integer> bobDemotesAlice = pool.submit(demote(bob, aliceId, startGate));
            startGate.countDown(); // release both threads at the same moment

            List<Integer> statuses = List.of(aliceDemotesBob.get(30, TimeUnit.SECONDS), bobDemotesAlice.get(30, TimeUnit.SECONDS));
            assertThat(statuses).containsExactlyInAnyOrder(200, 422);
        } finally {
            pool.shutdownNow();
        }

        // Ground truth from the database: exactly one ORG_ADMIN remains.
        String members = mockMvc.perform(get("/api/v1/users").param("size", "100")
                        .header(HttpHeaders.AUTHORIZATION, auth.login("alice-" + id + "@race.com", AuthTestClient.PASSWORD).bearer()))
                .andReturn().getResponse().getContentAsString();
        List<String> admins = JsonPath.read(members, "$.content[?(@.role == 'ORG_ADMIN')].id");
        assertThat(admins).hasSize(1);
    }

    private Callable<Integer> demote(Session actor, String targetId, CountDownLatch startGate) {
        return () -> {
            startGate.await();
            return mockMvc.perform(put("/api/v1/users/" + targetId).header(HttpHeaders.AUTHORIZATION, actor.bearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"firstName\": \"Demoted\", \"lastName\": \"Admin\", \"role\": \"RECRUITER\"}"))
                    .andReturn().getResponse().getStatus();
        };
    }
}
