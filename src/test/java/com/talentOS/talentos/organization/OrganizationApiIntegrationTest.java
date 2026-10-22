package com.talentOS.talentos.organization;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Full stack: HTTP (MockMvc) → controller → service → repository → PostgreSQL (talentos_test).
 * @Transactional rolls back after each test, so tests never see each other's data.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OrganizationApiIntegrationTest {

    private static final String BASE = "/api/v1/organizations";
    private static final String UUID_V7 = "^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[0-9a-f]{4}-[0-9a-f]{12}$";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void fullLifecycle() throws Exception {
        String id = create("{\"name\": \"Acme Corp\"}");

        mockMvc.perform(get(BASE + "/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("acme-corp"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(put(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Acme Corporation\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Acme Corporation"))
                .andExpect(jsonPath("$.slug").value("acme-corp")); // slug is immutable

        mockMvc.perform(post(BASE + "/" + id + "/suspend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));

        mockMvc.perform(post(BASE + "/" + id + "/suspend"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.message").value("Only an active organization can be suspended"));

        mockMvc.perform(post(BASE + "/" + id + "/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(delete(BASE + "/" + id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(BASE + "/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        mockMvc.perform(delete(BASE + "/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void createReturns201WithLocationAndUuidV7() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Globex\", \"slug\": \"globex-hq\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/api/v1/organizations/[0-9a-f-]{36}$")))
                .andExpect(jsonPath("$.id").value(matchesPattern(UUID_V7)))
                .andExpect(jsonPath("$.slug").value("globex-hq"))
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    void duplicateSlugIsConflictEvenAfterSoftDelete() throws Exception {
        String id = create("{\"name\": \"Initech\"}");

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Initech\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("Organization slug 'initech' is already taken"));

        mockMvc.perform(delete(BASE + "/" + id)).andExpect(status().isNoContent());

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Initech\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidCreateRequestReportsEveryField() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"   \", \"slug\": \"Bad Slug!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[?(@.field == 'name')].message").value("Name is required"))
                .andExpect(jsonPath("$.errors[?(@.field == 'slug')]").exists());
    }

    @Test
    void listIsPaginatedSortedAndFilterable() throws Exception {
        create("{\"name\": \"Charlie Co\"}");
        String alphaId = create("{\"name\": \"Alpha Co\"}");
        create("{\"name\": \"Bravo Co\"}");
        String deletedId = create("{\"name\": \"Zulu Co\"}");
        mockMvc.perform(post(BASE + "/" + alphaId + "/suspend")).andExpect(status().isOk());
        mockMvc.perform(delete(BASE + "/" + deletedId)).andExpect(status().isNoContent());

        mockMvc.perform(get(BASE).param("size", "2").param("sort", "name,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].name").value("Alpha Co"))
                .andExpect(jsonPath("$.content[1].name").value("Bravo Co"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3)) // deleted one is excluded
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get(BASE).param("status", "SUSPENDED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name").value("Alpha Co"));
    }

    @Test
    void listRejectsBadParametersAndCapsPageSize() throws Exception {
        mockMvc.perform(get(BASE).param("sort", "deletedAt,desc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get(BASE).param("status", "BANANA"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'status'"));

        mockMvc.perform(get(BASE).param("status", "DELETED"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(BASE).param("size", "5000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void malformedOrUnknownIdIsHandled() throws Exception {
        mockMvc.perform(get(BASE + "/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get(BASE + "/0199e3a0-0000-7000-8000-000000000000"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.path").value(endsWith("/0199e3a0-0000-7000-8000-000000000000")));
    }

    private String create(String json) throws Exception {
        String body = mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }
}
