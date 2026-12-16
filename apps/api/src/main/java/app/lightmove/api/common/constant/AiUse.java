package app.lightmove.api.common.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import org.jspecify.annotations.Nullable;

/**
 * Each use of a language model that leaves something on a person's record, with the fixed words a subject access
 * export gives about it (#919, GDPR Art. 15(1)(h): "meaningful information about the logic involved"). Written from
 * the prompt each one runs, named by {@link #promptFile}; {@code AiLogicCatalogTest} makes every prompt either one of
 * these or a use that leaves nothing about anyone, so a new prompt cannot reach a person unexplained. The workspace's
 * #922 switches are named where they apply.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum AiUse {

    BACKGROUND("candidate-ai-enrich-system.st", "Background proposals: years of experience, seniority",
            "When one of these is missing from your record, a language model reads your LinkedIn profile with the"
                    + " team's notes and documents on you, contact details taken out, and proposes its most probable"
                    + " value: years of experience from your earliest dated role or your graduation year; and the level"
                    + " of your current role (Board, C-Suite, N-1, N-2 or N-3) from your title, the size of your"
                    + " employer and your career. A value already on your record is never replaced, and each proposal"
                    + " is marked as the AI's until a consultant confirms or changes it. A language model never"
                    + " proposes your nationality or your gender."),

    ASSESSMENT_DRAFT("candidate-scorecard-draft-system.st", "Assessment draft",
            "When a consultant asks for it, a language model drafts the consultant's assessment of you against one"
                    + " position's brief: for each competency the brief scores, the evidence it found and a score from"
                    + " 0 to 10 against a fixed scale, and a written report. It reads your profile, the team's notes,"
                    + " the documents on file and the transcripts of calls the team recorded with you, contact details"
                    + " taken out; it is never given your compensation. Technical competencies may be scored from any"
                    + " of these; a technical score read from your career alone is held between 3 and 7 and marked as"
                    + " inferred. Behavioural competencies, your working style and your motivation are drafted only"
                    + " from the team's notes and recorded calls, never from your career history, profile or CV;"
                    + " without a note or a call that speaks to one, it is left unscored and marked as insufficient"
                    + " evidence. Each drafted score and section lists the notes, calls, documents or profile it rests"
                    + " on. The weighting and the total are calculated by the software, not by the model, in whole"
                    + " points. Each drafted score and section stays marked as the AI's draft until a consultant"
                    + " confirms it, changes it or clears it, one at a time; nothing is submitted until every draft has"
                    + " been confirmed by a person. What the AI drafted and what the consultant decided are kept side by"
                    + " side, seen only by the team. It can be asked for only while the workspace holding your record"
                    + " has AI-drafted assessments switched on."),

    MEETING_SUMMARY("meeting-summary-system.st", "Call notes from the Notetaker",
            "When a consultant records a call with you through the Notetaker, a language model reads the transcript"
                    + " and the position's brief, contact details taken out, and writes the call's note: an overview,"
                    + " the key points you made, and what you said about your motivation, package, notice and"
                    + " mobility. It states only what the transcript says. The note is filed under the consultant's"
                    + " name, who can edit it."),

    CALL_CHANGES("call-changes-system.st", "Changes suggested from a call",
            "After a recorded call, a language model compares the transcript with your record and lists what you"
                    + " said that would change it (such as your notice period, package, location, willingness to"
                    + " relocate or motivation) and the consultant's next steps, each with your words quoted and the"
                    + " time they were said. Nothing is written to your record until a consultant reviews each item,"
                    + " edits it if needed and applies it."),

    INTERVIEW_PLAN("interview-plan-system.st", "Interview questions",
            "Before a call, a language model may draft questions for the consultant: open questions for each"
                    + " competency of the position, and polite questions about facts missing from your record. It"
                    + " reads the brief, your profile and the team's notes and documents, and is told which facts are"
                    + " missing, never their values. The consultant edits and chooses every question; nothing it"
                    + " writes is said to you unchecked."),

    LIVE_COACH("interview-coach-system.st", "Live copilot during a call",
            "During a recorded call, where the consultant switched it on, a language model reads the transcript as"
                    + " it is spoken and shows only the consultant which competencies and missing facts your answers"
                    + " have covered and which prepared questions were asked. Only your own words count as evidence."
                    + " Its reading is kept with the recording; the lines streamed during the call are deleted when the"
                    + " call ends."),

    OUTREACH_OPENER("outreach-opener-system.st", "Opening line of an email",
            "For a first email to you in a sequence, a language model wrote one or two opening sentences from your"
                    + " LinkedIn profile and a few facts about the role. It is never told the hiring company and never"
                    + " states money. The consultant can review and edit it before the sequence starts."),

    REPORT_CV_FACTS("confidential-report-cv-facts-system.st", "Confidential report: facts from your CV",
            "When a consultant creates a confidential report on you for one position, a language model reads the CV"
                    + " they chose, email addresses and phone numbers taken out, and copies from it your current"
                    + " role, languages, employers and roles, education and training. Each item must quote the CV,"
                    + " and the software keeps only what it finds in the CV word for word. It is told never to"
                    + " record your date of birth, age, marital status, nationality, gender or pay. The consultant"
                    + " reviews and edits every value before the report is created, and the report is for the"
                    + " hiring company that position is for."),

    REPORT_NARRATIVE("confidential-report-narrative-system.st", "Confidential report: evaluation",
            "When a confidential report on you is created and the consultant's own assessment has not already"
                    + " written them, a language model drafts the report's summary, what you would bring, your"
                    + " working style and your motivation, from your CV, the transcripts of calls recorded with you"
                    + " for that position and the team's notes, contact details taken out; it is never given the"
                    + " package recorded on your file. Each part must quote the material it rests on, and the software"
                    + " drops a part whose quotes it cannot find, or that it finds stating your age, family,"
                    + " nationality, gender, religion, health, ethnicity or a figure of your pay. Every drafted part is"
                    + " marked as the AI's and the consultant edits or removes it before the report is created. It"
                    + " runs only while the workspace has AI-drafted assessments switched on."),

    REPORT_TEMPLATE_PARTS("confidential-report-template-parts-system.st",
            "Confidential report: your firm's own parts",
            "When a confidential report on you is created in a firm's own report template, a language model writes"
                    + " the parts that template asks for that no other field holds (a reason for a move, interests,"
                    + " a note per role), each to the instruction the firm wrote, from your CV, the transcripts of"
                    + " calls recorded with you for that position and the team's notes, contact details taken out;"
                    + " it is never given the package recorded on your file. Each part must quote the material it"
                    + " rests on, and the software drops a part whose quotes it cannot find. It is told never to state"
                    + " or guess your age, marital status, nationality, gender, religion, health or ethnicity, and the"
                    + " software drops a part it finds stating one of them or a figure of your pay. The consultant"
                    + " edits or removes every part before the report is created. It runs only while the workspace has"
                    + " AI-drafted assessments switched on."),

    EARLIER_ASSESSMENT(null, "An earlier AI assessment",
            "An earlier version of Uncava asked a language model for a summary of your fit for a position, with a"
                    + " score per assessment panel and the points for and against. It is no longer made or shown, and"
                    + " is included because a copy is still held on your record for that position.");

    /** The one statement every export carries, whichever uses applied (GDPR Art. 22). */
    public static final String NO_SOLELY_AUTOMATED_DECISION = "No decision about you is made by automated means"
            + " alone. Everything a language model proposes is shown to the team as the AI's, and a consultant decides"
            + " what to keep, what to change and whether to approach you. The models are given your record as data to"
            + " read; your contact details are taken out of what they read, and the compensation on your record and"
            + " the team's own columns are never sent.";

    /** The prompt under {@code src/main/resources/prompts}, or null for a use no prompt runs any more. */
    private final @Nullable String promptFile;
    private final String title;
    private final String logic;
}
