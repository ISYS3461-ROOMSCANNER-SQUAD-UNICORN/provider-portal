package com.roomscanner.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PropertyBranchApiTests {
        private static final UUID CURRENT_PROVIDER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
        private static final UUID OTHER_PROVIDER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
        private static final String TEST_NAME_PREFIX = "property-module-test-";

        @Autowired
        private MockMvc mvc;

        @Autowired
        private JdbcTemplate jdbc;

        private UUID cityId;

        @BeforeEach
        void setUp() {
                // Remove test branch
                jdbc.update("DELETE FROM branch WHERE name LIKE ?", TEST_NAME_PREFIX + "%");
                // Get a cityId for testing
                cityId = jdbc.queryForObject(
                                "SELECT id FROM city WHERE country_code = 'US' ORDER BY name LIMIT 1",
                                UUID.class);
        }

        @AfterEach
        void cleanUp() {
                // Remove test branch
                jdbc.update("DELETE FROM branch WHERE name LIKE ?", TEST_NAME_PREFIX + "%");
        }

        @Test
        void createBranchAssignsTheCurrentProviderAndPersistsTrimmedValues() throws Exception {
                // Send POST create branch request
                mvc.perform(post("/api/v1/properties/branches")
                                .with(receptionist()).with(csrf())
                                .contentType("application/json")
                                .content("""
                                                {
                                                  "name": "  %sNew York Office  ",
                                                  "address": "  10 Test Street  ",
                                                  "cityId": "%s"
                                                }
                                                """.formatted(TEST_NAME_PREFIX, cityId)))
                                .andExpect(status().isNoContent());

                // Verify branch is created
                var created = jdbc.queryForMap(
                                "SELECT provider_id, name, address, city_id FROM branch WHERE name = ?",
                                TEST_NAME_PREFIX + "New York Office");

                assertThat(created.get("provider_id")).isEqualTo(CURRENT_PROVIDER_ID);
                assertThat(created.get("name")).isEqualTo(TEST_NAME_PREFIX + "New York Office");
                assertThat(created.get("address")).isEqualTo("10 Test Street");
                assertThat(created.get("city_id")).isEqualTo(cityId);
        }

        @Test
        void listReturnsOnlyBranchesOwnedByTheCurrentProvider() throws Exception {
                // Insert test branches: 1 for CURRENT_PROVIDER_ID, 1 for OTHER_PROVIDER_ID
                UUID ownBranchId = insertBranch(
                                CURRENT_PROVIDER_ID, TEST_NAME_PREFIX + "Owned");
                insertBranch(OTHER_PROVIDER_ID, TEST_NAME_PREFIX + "NotOwned");

                // Verify GET branches only returns branches of CURRENT_PROVIDER_ID
                mvc.perform(get("/api/v1/properties/branches")
                                .with(receptionist()).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].id").value(ownBranchId.toString()))
                                .andExpect(jsonPath("$[0].name").value(TEST_NAME_PREFIX + "Owned"));
        }

        @Test
        void providerCannotReadAnotherProvidersBranch() throws Exception {
                // Insert another provider's branch
                UUID otherBranchId = insertBranch(OTHER_PROVIDER_ID, TEST_NAME_PREFIX + "Private");

                // GET branchId does not return
                mvc.perform(get("/api/v1/properties/branches/{branchId}", otherBranchId)
                                .with(receptionist()).with(csrf()))
                                .andExpect(status().isNotFound());
        }

        @Test
        void providerCannotUpdateAnotherProvidersBranch() throws Exception {
                // Insert another provider's branch
                UUID otherBranchId = insertBranch(OTHER_PROVIDER_ID, TEST_NAME_PREFIX + "Protected");

                // Send PUT update name for that branch
                mvc.perform(put("/api/v1/properties/branches/{branchId}", otherBranchId)
                                .with(receptionist()).with(csrf())
                                .contentType("application/json")
                                .content(updateBody(TEST_NAME_PREFIX + "Changed", cityId)))
                                .andExpect(status().isNotFound());

                // Verify branch name does not change
                assertThat(jdbc.queryForObject(
                                "SELECT name FROM branch WHERE id = ?", String.class, otherBranchId))
                                .isEqualTo(TEST_NAME_PREFIX + "Protected");
        }

        @Test
        void createRejectsBlankNameAndAddress() throws Exception {
                mvc.perform(post("/api/v1/properties/branches")
                                .with(receptionist()).with(csrf())
                                .contentType("application/json")
                                .content("""
                                                {"name":"   ","address":"Valid address","cityId":"%s"}
                                                """.formatted(cityId)))
                                .andExpect(status().isBadRequest());

                mvc.perform(post("/api/v1/properties/branches")
                                .with(receptionist()).with(csrf())
                                .contentType("application/json")
                                .content("""
                                                {"name":"Valid name","address":"   ","cityId":"%s"}
                                                """.formatted(cityId)))
                                .andExpect(status().isBadRequest());
        }

        @Test
        void createRejectsMissingCityIdAndUnknownCityId() throws Exception {
                mvc.perform(post("/api/v1/properties/branches")
                                .with(receptionist()).with(csrf())
                                .contentType("application/json")
                                .content("""
                                                {"name":"Valid name","address":"Valid address"}
                                                """))
                                .andExpect(status().isBadRequest());

                mvc.perform(post("/api/v1/properties/branches")
                                .with(receptionist()).with(csrf())
                                .contentType("application/json")
                                .content("""
                                                {
                                                  "name":"Valid name",
                                                  "address":"Valid address",
                                                  "cityId":"%s"
                                                }
                                                """.formatted(UUID.randomUUID())))
                                .andExpect(status().isBadRequest());
        }

        @Test
        void updateRejectsBlankNameAddressAndMissingCityId() throws Exception {
                UUID branchId = insertBranch(
                                CURRENT_PROVIDER_ID,
                                TEST_NAME_PREFIX + "UpdateValidation");

                // Blank name
                mvc.perform(put("/api/v1/properties/branches/{branchId}", branchId)
                                .with(receptionist()).with(csrf())
                                .contentType("application/json")
                                .content(updateBody("   ", cityId)))
                                .andExpect(status().isBadRequest());

                // Blank address
                mvc.perform(put("/api/v1/properties/branches/{branchId}", branchId)
                                .with(receptionist()).with(csrf())
                                .contentType("application/json")
                                .content("""
                                                {"name":"Valid name","address":"   ","cityId":"%s"}
                                                """.formatted(cityId)))
                                .andExpect(status().isBadRequest());

                // Missing cityId
                mvc.perform(put("/api/v1/properties/branches/{branchId}", branchId)
                                .with(receptionist()).with(csrf())
                                .contentType("application/json")
                                .content("""
                                                {"name":"Valid name","address":"Valid address","cityId":null}
                                                """))
                                .andExpect(status().isBadRequest());
        }

        @Test
        void visitorsWithoutALoginAreRefused() throws Exception {
                UUID branchId = insertBranch(CURRENT_PROVIDER_ID, TEST_NAME_PREFIX + "Closed");
                String body = updateBody(TEST_NAME_PREFIX + "Changed", cityId);

                mvc.perform(get("/api/v1/properties/branches")).andExpect(status().isUnauthorized());
                mvc.perform(post("/api/v1/properties/branches").with(csrf())
                                .contentType("application/json").content(body)).andExpect(status().isUnauthorized());
                mvc.perform(put("/api/v1/properties/branches/{branchId}", branchId).with(csrf())
                                .contentType("application/json").content(body)).andExpect(status().isUnauthorized());

                assertThat(jdbc.queryForObject("SELECT count(*) FROM branch WHERE name = ?", Integer.class,
                                TEST_NAME_PREFIX + "Changed")).isZero();
        }

        @Test
        void savingNeedsAFormTokenAndAProviderId() throws Exception {
                String body = updateBody(TEST_NAME_PREFIX + "Changed", cityId);
                mvc.perform(post("/api/v1/properties/branches").with(receptionist())
                                .contentType("application/json").content(body)).andExpect(status().isForbidden());
                mvc.perform(get("/api/v1/properties/branches").with(user("no-provider-id").roles("RECEPTIONIST")))
                                .andExpect(status().isForbidden());
        }

        private static RequestPostProcessor receptionist() {
                return user(CURRENT_PROVIDER_ID.toString()).roles("RECEPTIONIST");
        }

        private UUID insertBranch(UUID providerId, String name) {
                UUID id = UUID.randomUUID();
                jdbc.update("""
                                INSERT INTO branch (id, provider_id, name, address, city_id)
                                VALUES (?, ?, ?, ?, ?)
                                """, id, providerId, name, "Test address", cityId);
                return id;
        }

        private String updateBody(String name, UUID city) {
                return """
                                {"name":"%s","address":"Updated address","cityId":"%s"}
                                """.formatted(name, city);
        }
}
