package app.lightmove.api.universe.constant;

/** What each universe operation is for, as a model is told: one text for every door that offers it. */
public final class UniverseToolDescriptions {

    public static final String SEARCH_COMPANY_UNIVERSE = """
            Search the company universe and return the largest matching companies, biggest first. \
            Every argument is optional and an omitted one places no constraint, so give only what \
            the question asks for. Several countries or several industries may be given in one \
            search — a company matches any of them — so ask once for "retail and hospitality in the \
            UAE and Saudi Arabia" rather than once per pair. Common spellings of a country or an \
            industry are understood ("UAE", "KSA", "Retail"); any the universe does not know come \
            back as unrecognisedSpellings — check those with describeMarket. The answer says how \
            many companies matched in \
            total and how many are shown — when those differ you are seeing the largest, not all of \
            them, so narrow the search rather than reporting the list as the whole market. Each \
            company comes with an Apollo account id, which is what identifies it everywhere else, \
            and a mandateStage when this mandate has already filed it (inUniverse, shortlisted or \
            declined). When an industry is given, the answer also lists the industries adjacent to it.""";

    public static final String DESCRIBE_MARKET = """
            Report what the company universe holds: its industries grouped into sectors, the \
            countries it covers, the market segments, and the headcount and revenue bands — each \
            with how many companies it contains. Call this before searching when you are unsure how \
            an industry or a country is spelled, because a search only matches the exact spelling. \
            The counts are of the whole universe and are narrowed by nothing.""";

    public static final String ADJACENT_INDUSTRIES = """
            List the industries whose executives transfer well into the given industry, from the \
            firm's own adjacency list. Call it whenever the consultant is looking at one sector, and \
            offer the adjacent industries that suit this role as the next place to look. Only an \
            industry listed here may be offered as adjacent. An empty list means the industry is not \
            spelled as the universe spells it — check with describeMarket.""";

    public static final String LOOK_UP_COMPANIES_BY_NAME = """
            Check companies you know of by name, when the question asks for the leading or best \
            companies in a sector and country. Pass up to ten real, currently operating companies you \
            are confident of, by their common name — local ones and the global companies operating in \
            that country. For a global brand run there by a local franchise partner or distributor, \
            give the partner as localOperator (Carrefour in the UAE: Majid Al Futtaim). Each comes back \
            as UNIVERSE (in the company universe, with an Apollo account id), RESEARCHED (found on \
            LinkedIn, with a LinkedIn slug and its real headcount), OFF_LIMITS (ruled out by the \
            client), UNVERIFIED (could not be confirmed anywhere) or NOT_CHECKED. global marks a \
            company found as its own headquarters abroad; operates names the brand a company runs \
            locally; mandateStage is set when this mandate has already filed the company \
            (inUniverse, shortlisted or declined). State figures only as returned here. Call it once \
            per answer.""";

    public static final String IDENTIFY_COMPANY = """
            Find which company a name means, before looking for companies like it. Answers every company \
            the name could be — in the company database first, on LinkedIn when the database has none — \
            each with what it does (about, niche keywords), its industry, city and headcount. matches is \
            ONE, SEVERAL (namesakes or sister companies — the consultant must choose) or NONE. Pass the \
            chosen one's apolloAccountId, or its linkedinSlug where it has no account id, to \
            findSimilarCompanies.""";

    public static final String FIND_SIMILAR_COMPANIES = """
            Find companies like one company — its competitors and peers: the same niche first (the rare \
            keywords they share), then the same sector, then a similar headcount. When too few match, the \
            headcount and then the sector are loosened, one at a time, and loosened lists each criterion \
            given up; the country never is. The company database is searched first and LinkedIn only for \
            what it lacks. Each company comes with an apolloAccountId or a linkedinSlug for \
            proposeCompanies, the niche keywords it shares, and a mandateStage when this mandate already \
            filed it. shortOf is how many fewer than asked could be found in those countries.""";

    public static final String SEARCH_COMPANIES_BY_ACTIVITY = """
            Find companies by what they do when nobody has named one — "watch distributors", "luxury \
            boutiques", "cold-chain logistics". Pass one to four single words for the activity or the \
            product ("watch", "distributor"), not the country, the industry or the size, which have \
            their own arguments — and the country always, the brief's when the question gives none. The company database is searched by the keywords companies describe themselves \
            with, and LinkedIn for what it lacks. Each company comes with an apolloAccountId or a \
            linkedinSlug for proposeCompanies, the keywords that matched, and a mandateStage when this \
            mandate already filed it.""";

    public static final String READ_COMPANY_DETAILS = """
            Read what companies do — industry, sector, country, city, headcount, founding year, a short \
            about and their niche keywords — to rank, tier or compare them. Pass the keys of an earlier \
            answer's <suggested_companies> rows (the apolloAccountId or linkedinSlug after the bracket), \
            up to 50, in any order; they come back in the order given. notFound lists keys nothing is \
            known about.""";

    public static final String LIST_MANDATE_COMPANIES = """
            Read the companies this mandate has already filed at one stage — "my shortlist", "the \
            universe", "the declined ones" — with what each does, to rank, tier or compare them. Answers \
            the stage it read, the first 100 in name order, and total, how many the stage holds.""";

    public static final String LIST_MAPPED_EXECUTIVES = """
            List the executives this mandate has mapped, first mapped first, with their title, \
            company, seniority, status and location. Every argument is optional. The answer says \
            how many matched in total and how many are shown — when those differ, ask for the next \
            page or narrow the question rather than reporting the list as everyone. When \
            companyNameTooBroad is true the name matched more companies than one read takes: say so \
            and ask for a fuller name rather than reporting the count as complete.""";

    public static final String READ_EXECUTIVE_PROFILE = """
            Read one mapped executive's profile: their current role, summary, career, education, \
            skills and languages. Takes the candidateId listMappedExecutives returned. Answers null \
            when this mandate has no such executive, or processing of them is restricted.""";

    public static final String COMPANIES_WITHOUT_EXECUTIVES = """
            List the companies in this mandate's universe with no executive mapped at them yet — \
            where mapping still has to be done. The answer gives the count and up to a page of names.""";

    private UniverseToolDescriptions() {
    }
}
