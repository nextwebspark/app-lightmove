package app.lightmove.api.dataimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.ApolloUniverse;
import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * Importing a consultant's spreadsheet into a mandate's Companies grid, end to end.
 *
 * <p>The context runs on {@code StubChatModel}, whose fixed reply will not bind to a mapping — so
 * every mapping here comes from {@code HeuristicColumnMatcher}. That is deliberate rather than a
 * limitation: it is the path a user without Application Default Credentials gets, and the one worth
 * proving works against a real database.
 */
@IntegrationTest
class SpreadsheetImportIntegrationTest extends FlowTestSupport {

    @Autowired @FixtureJdbc JdbcTemplate db;

    private ApolloUniverse universe;

    @BeforeEach
    void freshUniverse() {
        universe = new ApolloUniverse(db);
        universe.reset();
    }

    @Test
    @DisplayName("a companies-only file lands every row In universe, sourced as an import")
    void importsCompaniesOnly() throws Exception {
        String admin = adminOf("Import Companies Firm");
        String projectId = project(admin);

        JsonNode summary = importFile(admin, projectId, """
                Company,Sector,Country,Headcount
                ACWA Power,Energy,Saudi Arabia,3000
                Agthia Group,Food,UAE,1200
                """);

        assertThat(summary.get("companiesCreated").asInt()).isEqualTo(2);
        assertThat(summary.get("candidatesCreated").asInt()).isZero();

        JsonNode universe = companies(admin, projectId);
        assertThat(universe.get("counts").get("inUniverse").asInt()).isEqualTo(2);
        JsonNode first = universe.get("companies").get(0);
        assertThat(first.get("source").asText()).isEqualTo("csv");
        assertThat(first.get("numEmployees").asInt()).isIn(3000, 1200);
    }

    @Test
    @DisplayName("a company the universe carries still lands as the file wrote it")
    void keepsTheFilesOwnFiguresOverTheMarkets() throws Exception {
        // A plugin capture resolves its company against the market — it read a name off a page and
        // the market knows the rest. An import must not: the file's figures are the reason it was
        // uploaded, and replacing them with the export's discards the import.
        universe.company("acc-acwa", "ACWA Power").employees(9999).country("Saudi Arabia").insert();
        String admin = adminOf("Import Market Firm");
        String projectId = project(admin);

        importFile(admin, projectId, """
                Company,Headcount
                ACWA Power,3000
                """);

        JsonNode company = companies(admin, projectId).get("companies").get(0);
        assertThat(company.get("source").asText()).isEqualTo("csv");
        assertThat(company.get("apolloAccountId").isNull()).isTrue();
        assertThat(company.get("numEmployees").asInt()).isEqualTo(3000);
    }

    @Test
    @DisplayName("two rows naming one company the market renames still land as two people at one row")
    void doesNotLoseRowsToAMarketRename() throws Exception {
        // The failure this pins: resolved against the market, row one lands under "ACWA Power
        // Company", row two looks up "ACWA Power", misses, captures again — and is refused as
        // already held. A file of a hundred people would lose nearly all of them.
        universe.company("acc-acwa", "ACWA Power Company").employees(9999).insert();
        String admin = adminOf("Import Rename Firm");
        String projectId = project(admin);

        JsonNode summary = importFile(admin, projectId, """
                Company,Full Name,Job Title
                ACWA Power,Layla Haddad,CFO
                ACWA Power,Omar Nasser,COO
                """);

        assertThat(summary.get("rowErrors")).isEmpty();
        assertThat(summary.get("companiesCreated").asInt()).isEqualTo(1);
        assertThat(summary.get("candidatesCreated").asInt()).isEqualTo(2);
        assertThat(companies(admin, projectId).get("companies").get(0).get("companyName").asText())
                .isEqualTo("ACWA Power");
    }

    @Test
    @DisplayName("re-importing a market-named company updates it rather than being refused the edit")
    void reImportsACompanyTheMarketAlsoCarries() throws Exception {
        universe.company("acc-agthia", "Agthia Group").employees(9999).insert();
        String admin = adminOf("Import Market Reimport Firm");
        String projectId = project(admin);
        importFile(admin, projectId, """
                Company,Headcount
                Agthia Group,1200
                """);

        JsonNode second = importFile(admin, projectId, """
                Company,Headcount
                Agthia Group,1500
                """);

        assertThat(second.get("rowErrors")).isEmpty();
        assertThat(second.get("companiesUpdated").asInt()).isEqualTo(1);
        assertThat(companies(admin, projectId).get("companies").get(0).get("numEmployees").asInt())
                .isEqualTo(1500);
    }

    @Test
    @DisplayName("a candidates-only file maps people with no company at all")
    void importsCandidatesOnly() throws Exception {
        String admin = adminOf("Import People Firm");
        String projectId = project(admin);

        JsonNode summary = importFile(admin, projectId, """
                Full Name,Job Title,Work Email
                Layla Haddad,Chief Financial Officer,layla@acwa.example
                """);

        assertThat(summary.get("candidatesCreated").asInt()).isEqualTo(1);
        assertThat(summary.get("companiesCreated").asInt()).isZero();

        JsonNode people = candidates(admin, projectId);
        assertThat(people.get("candidates").get(0).get("fullName").asText()).isEqualTo("Layla Haddad");
        // V36's whole point: a researcher meets people at companies the universe does not carry.
        assertThat(people.get("candidates").get(0).get("triageCompanyId").isNull()).isTrue();
        assertThat(people.get("candidates").get(0).get("source").asText()).isEqualTo("csv");
        // The address the file carried is in the ledger under the file's own door.
        JsonNode emails = people.get("candidates").get(0).get("contacts").get("emails");
        assertThat(emails).hasSize(1);
        assertThat(emails.get(0).get("address").asText()).isEqualTo("layla@acwa.example");
        assertThat(emails.get(0).get("source").asText()).isEqualTo("csv");
    }

    @Test
    @DisplayName("background lands through its own door: citizenship as a code, an unreadable cell left out and said so")
    void importsBackgroundThroughItsDoor() throws Exception {
        String admin = adminOf("Import Background Firm");
        String projectId = project(admin);

        JsonNode summary = importFile(admin, projectId, """
                Full Name,Local national,Nationality,Gender
                Layla Haddad,Not a local national,Lebanese,F
                Hind Al Suwaidi,UAE national,United Arab Emirates,female
                Omar Farouk,Maybe,Martian,Unsure
                """);

        assertThat(summary.get("candidatesCreated").asInt()).isEqualTo(3);
        assertThat(summary.get("rowErrors")).isEmpty();
        assertThat(summary.get("rowWarnings")).as("Local national, Nationality and Gender alike").hasSize(3);
        assertThat(summary.get("rowWarnings").findValuesAsString("rowNumber")).containsOnly("3");
        assertThat(candidates(admin, projectId).get("candidates").get(0).has("nationality")).isFalse();
        assertThat(db.queryForList("""
                select full_name, local_national, nationality, gender from app_lm_person
                where workspace_id = (select workspace_id from app_lm_project where id = ?::uuid) order by full_name""",
                projectId))
                .extracting(row -> row.get("full_name") + ":" + row.get("local_national") + ":" + row.get("nationality")
                        + ":" + row.get("gender"))
                .containsExactly("Hind Al Suwaidi:UAE_NATIONAL:AE:FEMALE", "Layla Haddad:NOT_LOCAL_NATIONAL:LB:FEMALE",
                        "Omar Farouk:null:null:null");

        importFile(admin, projectId, """
                Full Name,Gender
                Layla Haddad,
                """);
        assertThat(db.queryForObject("""
                select nationality from app_lm_person where full_name = 'Layla Haddad'
                and workspace_id = (select workspace_id from app_lm_project where id = ?::uuid)""",
                String.class, projectId)).as("a later file without the column clears nothing").isEqualTo("LB");
    }

    @Test
    @DisplayName("a combined file maps each person to the company on their own row")
    void importsCompaniesAndPeopleTogether() throws Exception {
        String admin = adminOf("Import Both Firm");
        String projectId = project(admin);

        JsonNode summary = importFile(admin, projectId, """
                Company,Full Name,Job Title
                ACWA Power,Layla Haddad,CFO
                ACWA Power,Omar Nasser,COO
                Agthia Group,Sara Mansour,CEO
                """);

        // Two people at one company is two rows in the file and one company in the universe — the
        // grid's own row shape, and the reason the import cannot just count rows.
        assertThat(summary.get("companiesCreated").asInt()).isEqualTo(2);
        assertThat(summary.get("candidatesCreated").asInt()).isEqualTo(3);

        JsonNode people = candidates(admin, projectId);
        assertThat(people.get("candidates")).allSatisfy(person ->
                assertThat(person.get("triageCompanyId").isNull()).isFalse());
    }

    @Test
    @DisplayName("re-importing a corrected file updates the rows rather than duplicating them")
    void reImportUpdatesRatherThanDuplicating() throws Exception {
        String admin = adminOf("Import Reimport Firm");
        String projectId = project(admin);
        importFile(admin, projectId, """
                Company,Headcount,Full Name,Job Title
                ACWA Power,3000,Layla Haddad,CFO
                """);

        JsonNode second = importFile(admin, projectId, """
                Company,Headcount,Full Name,Job Title
                ACWA Power,3500,Layla Haddad,Group CFO
                """);

        assertThat(second.get("companiesCreated").asInt()).isZero();
        assertThat(second.get("companiesUpdated").asInt()).isEqualTo(1);
        assertThat(second.get("candidatesUpdated").asInt()).isEqualTo(1);

        assertThat(companies(admin, projectId).get("totalCount").asInt()).isEqualTo(1);
        assertThat(companies(admin, projectId).get("companies").get(0).get("numEmployees").asInt())
                .isEqualTo(3500);
        assertThat(candidates(admin, projectId).get("candidates").get(0).get("title").asText())
                .isEqualTo("Group CFO");
    }

    @Test
    @DisplayName("re-importing people without a company column leaves each one under the company they are at")
    void aPeopleOnlyReImportNeverUnmapsAnyone() throws Exception {
        String admin = adminOf("Import Keeps Company Firm");
        String projectId = project(admin);
        importFile(admin, projectId, """
                Company,Full Name,Work Email
                ACWA Power,Layla Haddad,layla@acwa.example
                """);
        String companyId = companies(admin, projectId).get("companies").get(0).get("id").asText();

        JsonNode second = importFile(admin, projectId, """
                Full Name,Work Email,Job Title
                Layla Haddad,layla@acwa.example,Group CFO
                """);

        assertThat(second.get("candidatesUpdated").asInt()).isEqualTo(1);
        JsonNode layla = candidates(admin, projectId).get("candidates").get(0);
        assertThat(layla.get("triageCompanyId").asText()).isEqualTo(companyId);
        assertThat(layla.get("companyName").asText()).isEqualTo("ACWA Power");
        assertThat(layla.get("title").asText()).isEqualTo("Group CFO");
    }

    @Test
    @DisplayName("a re-import keeps what a colleague recorded the person expects of a move")
    void aReImportKeepsWhatTheyExpect() throws Exception {
        String admin = adminOf("Import Keeps Expectations Firm");
        String projectId = project(admin);
        importFile(admin, projectId, """
                Company,Full Name,Job Title
                ACWA Power,Layla Haddad,CFO
                """);
        String candidateId = candidates(admin, projectId).get("candidates").get(0).get("id").asText();
        mvc.perform(put("/api/v1/projects/" + projectId + "/candidates/" + candidateId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Layla Haddad","title":"CFO",
                                 "compensation":{"currency":"AED",
                                                 "expectations":{"expectedTotalPackage":4000000,
                                                                 "mobility":"region","availableFrom":"Jan 2027"}}}"""))
                .andExpect(status().isOk());

        JsonNode second = importFile(admin, projectId, """
                Company,Full Name,Job Title
                ACWA Power,Layla Haddad,Group CFO
                """);

        assertThat(second.get("candidatesUpdated").asInt()).isEqualTo(1);
        JsonNode layla = candidates(admin, projectId).get("candidates").get(0);
        assertThat(layla.get("title").asText()).isEqualTo("Group CFO");
        assertThat(layla.at("/compensation/expectations/expectedTotalPackage").asLong()).isEqualTo(4_000_000L);
        assertThat(layla.at("/compensation/expectations/mobility").asText()).isEqualTo("region");
        assertThat(layla.at("/compensation/expectations/availableFrom").asText()).isEqualTo("Jan 2027");
    }

    @Test
    @DisplayName("a re-import in another currency leaves the package as held while an expected package is on file")
    void aReImportNeverRelabelsAnExpectedPackage() throws Exception {
        String admin = adminOf("Import Expected Currency Firm");
        String projectId = project(admin);
        importFile(admin, projectId, """
                Company,Full Name,Job Title
                ACWA Power,Layla Haddad,CFO
                """);
        String candidateId = candidates(admin, projectId).get("candidates").get(0).get("id").asText();
        mvc.perform(put("/api/v1/projects/" + projectId + "/candidates/" + candidateId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Layla Haddad","title":"CFO",
                                 "compensation":{"currency":"AED","baseSalary":1500000,
                                                 "expectations":{"expectedTotalPackage":4000000}}}"""))
                .andExpect(status().isOk());

        importFile(admin, projectId, """
                Company,Full Name,Job Title,Currency,Base salary,Notice period
                ACWA Power,Layla Haddad,CFO,USD,500000,3 months
                """);

        JsonNode inDollars = candidates(admin, projectId).at("/candidates/0/compensation");
        assertThat(inDollars.get("currency").asText()).isEqualTo("AED");
        assertThat(inDollars.get("baseSalary").asLong()).isEqualTo(1_500_000L);
        assertThat(inDollars.get("noticePeriod").asText()).isEqualTo("3 months");
        assertThat(inDollars.at("/expectations/expectedTotalPackage").asLong()).isEqualTo(4_000_000L);

        importFile(admin, projectId, """
                Company,Full Name,Job Title,Currency,Base salary
                ACWA Power,Layla Haddad,CFO,AED,1600000
                """);

        JsonNode inDirhams = candidates(admin, projectId).at("/candidates/0/compensation");
        assertThat(inDirhams.get("baseSalary").asLong()).isEqualTo(1_600_000L);
        assertThat(inDirhams.at("/expectations/expectedTotalPackage").asLong()).isEqualTo(4_000_000L);
    }

    @Test
    @DisplayName("a company note is filed once whether its row creates the company or finds it already held")
    void aCompanyNoteReachesAHeldCompanyToo() throws Exception {
        String admin = adminOf("Import Company Note Firm");
        String projectId = project(admin);
        importFile(admin, projectId, """
                Company,Company Note
                ACWA Power,Met at ADIPEC
                """);

        JsonNode second = importFile(admin, projectId, """
                Company,Company Note,Full Name
                ACWA Power,Board is split on the move,Layla Haddad
                ACWA Power,Board is split on the move,Omar Khalil
                ACWA Power,Met at ADIPEC,Sara Al-Mansour
                """);

        assertThat(second.get("companiesCreated").asInt()).isZero();
        String companyId = companies(admin, projectId).get("companies").get(0).get("id").asText();
        JsonNode notes = body(mvc.perform(get("/api/v1/projects/" + projectId + "/triage/" + companyId + "/notes")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());
        List<String> bodies = new ArrayList<>();
        notes.forEach(note -> bodies.add(note.get("body").asText()));
        assertThat(bodies).containsExactlyInAnyOrder("Met at ADIPEC", "Board is split on the move");
        assertThat(db.queryForObject("""
                select count(*) from app_lm_audit_event
                where target_id = ? and event_type = 'COMPANY_NOTE_ADDED'""", Integer.class, projectId))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("a blank cell in a later file does not clear what the first one stored")
    void aBlankCellNeverClearsAStoredValue() throws Exception {
        String admin = adminOf("Import Blank Firm");
        String projectId = project(admin);
        importFile(admin, projectId, """
                Company,Sector,Headcount
                ACWA Power,Energy,3000
                """);

        // The second file is a name-and-country list. It knows nothing about headcount, which is not
        // the same as knowing the headcount is nothing.
        importFile(admin, projectId, """
                Company,Country
                ACWA Power,Saudi Arabia
                """);

        JsonNode company = companies(admin, projectId).get("companies").get(0);
        assertThat(company.get("numEmployees").asInt()).isEqualTo(3000);
        assertThat(company.get("industry").asText()).isEqualTo("Energy");
        assertThat(company.get("companyCountry").asText()).isEqualTo("Saudi Arabia");
    }

    @Test
    @DisplayName("a header no field covers becomes a project column, and its values land on the rows")
    void anUnknownHeaderBecomesACustomColumn() throws Exception {
        String admin = adminOf("Import Custom Firm");
        String projectId = project(admin);

        JsonNode summary = importFile(admin, projectId, """
                Company,Full Name,Ethnicity
                ACWA Power,Layla Haddad,Lebanese
                """);

        assertThat(summary.get("customColumnsCreated")).hasSize(1);
        assertThat(summary.get("customColumnsCreated").get(0).asText()).isEqualTo("Ethnicity");

        JsonNode columns = body(mvc.perform(get("/api/v1/projects/" + projectId + "/custom-columns")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn()).get("columns");
        assertThat(columns).hasSize(1);
        String fieldKey = columns.get(0).get("fieldKey").asText();
        assertThat(fieldKey).isEqualTo("ethnicity");
        assertThat(columns.get(0).get("target").asText()).isEqualTo("candidate");

        JsonNode person = candidates(admin, projectId).get("candidates").get(0);
        assertThat(person.get("customFields").get(fieldKey).asText()).isEqualTo("Lebanese");
    }

    @Test
    @DisplayName("importing the same extra header twice fills the column rather than making a second")
    void reusesACustomColumnAcrossImports() throws Exception {
        String admin = adminOf("Import Custom Twice Firm");
        String projectId = project(admin);
        importFile(admin, projectId, """
                Company,Full Name,Ethnicity
                ACWA Power,Layla Haddad,Lebanese
                """);

        JsonNode second = importFile(admin, projectId, """
                Company,Full Name,Ethnicity
                Agthia Group,Omar Nasser,Emirati
                """);

        assertThat(second.get("customColumnsCreated")).isEmpty();
        JsonNode columns = body(mvc.perform(get("/api/v1/projects/" + projectId + "/custom-columns")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn()).get("columns");
        assertThat(columns).hasSize(1);
    }

    @Test
    @DisplayName("a row with neither a company nor a person is reported, and the rest still import")
    void reportsABadRowWithoutLosingTheOthers() throws Exception {
        String admin = adminOf("Import Bad Row Firm");
        String projectId = project(admin);

        JsonNode summary = importFile(admin, projectId, """
                Company,Sector
                ACWA Power,Energy
                ,Food
                Agthia Group,Food
                """);

        assertThat(summary.get("companiesCreated").asInt()).isEqualTo(2);
        assertThat(summary.get("rowErrors")).hasSize(1);
        // Counted from the file's first data row, as a person reading it in Excel would.
        assertThat(summary.get("rowErrors").get(0).get("rowNumber").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("the preview writes nothing")
    void previewIsARead() throws Exception {
        String admin = adminOf("Import Preview Firm");
        String projectId = project(admin);

        JsonNode preview = body(mvc.perform(multipart("/api/v1/projects/" + projectId + "/import/preview")
                        .file(csv("""
                                Company,Full Name
                                ACWA Power,Layla Haddad
                                """))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(preview.get("rowCount").asInt()).isEqualTo(1);
        assertThat(preview.get("columns")).hasSize(2);
        assertThat(preview.get("columns").get(0).get("mapping").get("targetField").asText())
                .isEqualTo("companyName");
        assertThat(preview.get("availableFields").size()).isGreaterThan(10);
        assertThat(companies(admin, projectId).get("totalCount").asInt()).isZero();
    }

    @Test
    @DisplayName("a row whose email a person on another mandate holds maps that person, however it spells the name")
    void mapsThePersonAnotherMandateHoldsByEmail() throws Exception {
        String admin = adminOf("Import Pool Firm");
        String first = project(admin);
        String second = project(admin);
        String personId = body(mvc.perform(post("/api/v1/projects/" + first + "/candidates")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Layla Haddad","title":"Chief Financial Officer",
                                 "email":"Layla.Haddad@acwa.example"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("personId").asText();

        JsonNode summary = importFile(admin, second, """
                Full Name,Job Title,Work Email
                L. Haddad,CFO,layla.haddad@ACWA.example
                """);

        assertThat(summary.get("rowErrors")).isEmpty();
        assertThat(summary.get("candidatesCreated").asInt()).isEqualTo(1);
        JsonNode mapped = candidates(admin, second).get("candidates").get(0);
        assertThat(mapped.get("personId").asText()).isEqualTo(personId);
        assertThat(mapped.get("fullName").asText()).isEqualTo("Layla Haddad");
        assertThat(db.queryForObject("""
                SELECT count(*) FROM app_lm_person p JOIN app_lm_workspace_member m ON m.workspace_id = p.workspace_id
                JOIN app_lm_user u ON u.id = m.user_id WHERE u.email = ?""", Integer.class, "alok@" + domain))
                .isEqualTo(1);
        assertThat(db.queryForObject("SELECT source FROM app_lm_project_candidate WHERE project_id = ?::uuid",
                String.class, second)).isEqualTo("CSV");
        assertThat(db.queryForList("""
                SELECT kind || ' ' || (details ->> 'door') FROM app_lm_person_activity
                WHERE person_id = ?::uuid ORDER BY id""", String.class, personId))
                .containsExactly("ADDED_TO_POOL MANUAL", "MAPPED CSV");
    }

    @Test
    @DisplayName("a Note cell becomes a note on the person about this position, and importing it again adds none")
    void aNoteCellIsFiledOnceAsANote() throws Exception {
        String admin = adminOf("Import Note Firm");
        String projectId = project(admin);
        String sheet = """
                Full Name,Job Title,Work Email,Note
                Layla Haddad,CFO,layla@acwa.example,Strong on IFRS 17; wants Riyadh.
                """;

        importFile(admin, projectId, sheet);
        importFile(admin, projectId, sheet);

        String candidateId = candidates(admin, projectId).get("candidates").get(0).get("id").asText();
        JsonNode notes = body(mvc.perform(get("/api/v1/projects/" + projectId + "/candidates/" + candidateId
                        + "/notes").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(notes).hasSize(1);
        assertThat(notes.get(0).get("body").asText()).isEqualTo("Strong on IFRS 17; wants Riyadh.");
        assertThat(notes.get(0).get("kind").asText()).isEqualTo("general");
        assertThat(notes.get(0).get("projectTitle").asText()).isEqualTo("Head of Retail");
    }

    @Test
    @DisplayName("another workspace's project is not found, not forbidden")
    void refusesAProjectOutsideTheCallersWorkspace() throws Exception {
        String owner = adminOf("Import Tenant Firm");
        String projectId = project(owner);

        createWorkspace(verifiedUser("Nadia Rahman", "nadia@other-" + domain), "Other Firm");
        String outsider = login("nadia@other-" + domain);

        mvc.perform(multipart("/api/v1/projects/" + projectId + "/import/preview")
                        .file(csv("Company\nACWA Power\n"))
                        .header("Authorization", "Bearer " + outsider))
                // 404 rather than 403 on purpose: ProjectAccess scopes the project to the caller's
                // workspace before it looks at any seat, so a foreign id is never confirmed to exist.
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a file built from the template maps without asking the model")
    void theTemplateRoundTrips() throws Exception {
        // The whole point of offering a template: its headers are ones the matcher knows, so the
        // preview costs nothing at Vertex and the mapping needs no correcting.
        String admin = adminOf("Import Template Firm");
        String projectId = project(admin);

        String template = mvc.perform(get("/api/v1/projects/" + projectId + "/import/template")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String headerRow = template.lines().findFirst().orElseThrow();

        JsonNode preview = body(mvc.perform(multipart("/api/v1/projects/" + projectId + "/import/preview")
                        .file(csv(headerRow + "\nACWA Power,Energy,Saudi Arabia,Riyadh,3000,,Layla Haddad,CFO,C-Suite,layla@acwa.example,,\n"))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(preview.get("mappingSource").asText()).isEqualTo("exactHeaders");
        assertThat(preview.get("columns")).allSatisfy(column ->
                assertThat(column.get("mapping").get("targetField").isNull()).isFalse());
    }

    @Test
    @DisplayName("the template carries this mandate's own columns as well")
    void theTemplateCarriesCustomColumns() throws Exception {
        String admin = adminOf("Import Template Columns Firm");
        String projectId = project(admin);
        mvc.perform(post("/api/v1/projects/" + projectId + "/custom-columns")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"target":"candidate","label":"Ethnicity","dataType":"text"}"""))
                .andExpect(status().isCreated());

        String template = mvc.perform(get("/api/v1/projects/" + projectId + "/import/template")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(template.lines().findFirst().orElseThrow()).contains("Ethnicity");
    }

    @Test
    @DisplayName("a file with an unfamiliar header still reports where its mapping came from")
    void anUnfamiliarHeaderIsNotReportedAsExact() throws Exception {
        // StubChatModel's fixed reply will not bind, so this lands on the header matcher — which is
        // exactly what a run without Application Default Credentials gets, and it must say so.
        String admin = adminOf("Import Source Firm");
        String projectId = project(admin);

        JsonNode preview = body(mvc.perform(multipart("/api/v1/projects/" + projectId + "/import/preview")
                        .file(csv("""
                                Company,Ethnicity
                                ACWA Power,Lebanese
                                """))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(preview.get("mappingSource").asText()).isEqualTo("headerMatcher");
    }

    // helpers

    /** Previews, then commits the mapping the preview proposed — what the dialog does when nobody edits it. */
    @Test
    @DisplayName("a column that cannot be created names the column, so the mapping step is not a dead end")
    void aRefusedColumnNamesItself() throws Exception {
        // Columns are defined before the row loop and outside its per-row catch, so this fails the
        // whole commit. Unattributed it was a dead end: the mapping step named no column, and Import
        // would have failed identically however many times it was pressed.
        String admin = adminOf("Import Column Ceiling Firm");
        String projectId = project(admin);
        for (int i = 0; i < 40; i++) {
            mvc.perform(post("/api/v1/projects/" + projectId + "/custom-columns")
                            .header("Authorization", "Bearer " + admin)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"target":"candidate","label":"Filler %d","dataType":"text"}"""
                                    .formatted(i)))
                    .andExpect(status().isCreated());
        }

        String content = """
                Company,Full Name,Ethnicity
                ACWA Power,Layla Haddad,Lebanese
                """;
        JsonNode preview = body(mvc.perform(multipart("/api/v1/projects/" + projectId + "/import/preview")
                        .file(csv(content))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());
        var columns = new java.util.ArrayList<JsonNode>();
        preview.get("columns").forEach(column -> columns.add(column.get("mapping")));
        String mapping = json.writeValueAsString(java.util.Map.of("columns", columns));

        JsonNode problem = body(mvc.perform(multipart("/api/v1/projects/" + projectId + "/import/commit")
                        .file(csv(content))
                        .file(new MockMultipartFile("mapping", "mapping.json",
                                MediaType.APPLICATION_JSON_VALUE, mapping.getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict())
                .andReturn());

        assertThat(problem.get("code").asText()).isEqualTo("CUSTOM_COLUMN_LIMIT_REACHED");
        // Keyed by the uploaded column's index, which is what the mapping step renders its rows by.
        assertThat(problem.get("fieldErrors").get("columns[2]").asText()).contains("40");
        // And nothing was written, so a corrected mapping starts from the same place.
        assertThat(companies(admin, projectId).get("companies")).isEmpty();
    }

    @Test
    @DisplayName("a placeholder email is not an address, so it never merges two people")
    void aPlaceholderEmailDoesNotMergePeople() throws Exception {
        // Shipped: "n/a" was stored as an address, and row two matched row one by it and overwrote
        // their name and title with its own.
        String admin = adminOf("Import Placeholder Email Firm");
        String projectId = project(admin);

        JsonNode summary = importFile(admin, projectId, """
                Company,Full Name,Job Title,Email
                ACWA Power,Layla Haddad,CFO,n/a
                ACWA Power,Omar Nasser,COO,n/a
                """);

        assertThat(summary.get("rowErrors")).isEmpty();
        assertThat(summary.get("candidatesCreated").asInt()).isEqualTo(2);
        List<String> names = new ArrayList<>();
        candidates(admin, projectId).get("candidates").forEach(row -> names.add(row.get("fullName").asText()));
        assertThat(names).containsExactlyInAnyOrder("Layla Haddad", "Omar Nasser");
    }

    @Test
    @DisplayName("a shared address matches only the person whose name it was filed under")
    void aSharedEmailDoesNotMergePeople() throws Exception {
        String admin = adminOf("Import Shared Email Firm");
        String projectId = project(admin);

        JsonNode summary = importFile(admin, projectId, """
                Company,Full Name,Job Title,Email
                ACWA Power,Layla Haddad,CFO,info@acwapower.example
                ACWA Power,Omar Nasser,COO,info@acwapower.example
                """);

        assertThat(summary.get("candidatesCreated").asInt()).isEqualTo(2);
        assertThat(summary.get("candidatesUpdated").asInt()).isZero();
    }

    @Test
    @DisplayName("a re-import finds the person by LinkedIn profile, however the name was respelled")
    void reImportMatchesByLinkedInProfile() throws Exception {
        String admin = adminOf("Import Profile Match Firm");
        String projectId = project(admin);
        importFile(admin, projectId, """
                Company,Full Name,Job Title,LinkedIn
                ACWA Power,Jon Smith,CFO,https://www.linkedin.com/in/jon-smith-acwa/
                """);

        JsonNode second = importFile(admin, projectId, """
                Company,Full Name,Job Title,LinkedIn
                ACWA Power,Jonathan Smith,Group CFO,linkedin.com/in/Jon-Smith-ACWA
                """);

        assertThat(second.get("rowErrors")).isEmpty();
        assertThat(second.get("candidatesUpdated").asInt()).isEqualTo(1);
        JsonNode person = candidates(admin, projectId).get("candidates").get(0);
        assertThat(candidates(admin, projectId).get("totalCount").asInt()).isEqualTo(1);
        assertThat(person.get("title").asText()).isEqualTo("Group CFO");
        assertThat(person.get("linkedinUrl").asText()).isEqualTo("https://www.linkedin.com/in/jon-smith-acwa/");
    }

    @Test
    @DisplayName("a re-import overwriting an AI-proposed value is no one rejecting the answer, so nothing is counted")
    void aReImportOverAnAiValueDecidesNothing() throws Exception {
        String admin = adminOf("Import Over AI Value Firm");
        String projectId = project(admin);
        importFile(admin, projectId, """
                Company,Full Name,Job Title,Seniority
                ACWA Power,Layla Haddad,CFO,N-1
                """);
        int version = db.queryForObject("SELECT version FROM app_lm_platform_prompt_label "
                + "WHERE prompt_id = 'candidate-ai-enrich' AND label = 'production'", Integer.class);
        String candidateId = candidates(admin, projectId).get("candidates").get(0).get("id").asText();
        db.update("""
                UPDATE app_lm_person SET ai_inferred_fields = '["seniority"]', ai_inferred_by = jsonb_build_object(
                    'seniority', jsonb_build_object('promptId', 'candidate-ai-enrich', 'version', ?))
                WHERE id = (SELECT person_id FROM app_lm_project_candidate WHERE id = ?::uuid)
                """, version, candidateId);
        long decidedBefore = decisionsOn("candidate-ai-enrich", version);

        JsonNode second = importFile(admin, projectId, """
                Company,Full Name,Job Title,Seniority
                ACWA Power,Layla Haddad,CFO,C-Suite
                """);

        assertThat(second.get("candidatesUpdated").asInt()).isEqualTo(1);
        assertThat(candidates(admin, projectId).get("candidates").get(0).get("seniority").asText())
                .isEqualTo("C-Suite");
        assertThat(decisionsOn("candidate-ai-enrich", version)).isEqualTo(decidedBefore);
    }

    private long decisionsOn(String promptId, int version) {
        return db.queryForObject("SELECT coalesce(sum(accepted + changed), 0) "
                + "FROM app_lm_platform_prompt_outcome_daily WHERE prompt_id = ? AND version = ?",
                Long.class, promptId, version);
    }

    @Test
    @DisplayName("a revenue written with a magnitude is read at that magnitude")
    void readsAMagnitudeSuffix() throws Exception {
        String admin = adminOf("Import Magnitude Firm");
        String projectId = project(admin);

        importFile(admin, projectId, """
                Company,Revenue,Headcount
                ACWA Power,$1.2bn,5k
                """);

        JsonNode company = companies(admin, projectId).get("companies").get(0);
        assertThat(company.get("annualRevenue").asLong()).isEqualTo(1_200_000_000L);
        assertThat(company.get("numEmployees").asInt()).isEqualTo(5000);
    }

    private JsonNode importFile(String token, String projectId, String content) throws Exception {
        JsonNode preview = body(mvc.perform(multipart("/api/v1/projects/" + projectId + "/import/preview")
                        .file(csv(content))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn());

        var columns = new java.util.ArrayList<JsonNode>();
        preview.get("columns").forEach(column -> columns.add(column.get("mapping")));
        String mapping = json.writeValueAsString(java.util.Map.of("columns", columns));

        MvcResult committed = mvc.perform(multipart("/api/v1/projects/" + projectId + "/import/commit")
                        .file(csv(content))
                        .file(new MockMultipartFile("mapping", "mapping.json",
                                MediaType.APPLICATION_JSON_VALUE, mapping.getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return body(committed);
    }

    private JsonNode companies(String token, String projectId) throws Exception {
        return body(mvc.perform(get("/api/v1/projects/" + projectId + "/triage?status=inUniverse")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn());
    }

    private JsonNode candidates(String token, String projectId) throws Exception {
        return body(mvc.perform(get("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn());
    }

    private static MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "longlist.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    private String adminOf(String workspaceName) throws Exception {
        createWorkspace(verifiedUser("Alok Kumar", "alok@" + domain), workspaceName);
        return login("alok@" + domain);
    }

    private String project(String token) throws Exception {
        String clientId = body(mvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customName":"Import Client %s"}"""
                                .formatted(java.util.UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        return body(mvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":"%s","positionTitle":"Head of Retail"}
                                """.formatted(clientId)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }
}
