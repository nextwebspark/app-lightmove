package app.lightmove.api.universe.service;

import app.lightmove.api.triagecompany.model.CapturedCompanyDetails;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A listener that keeps everything a universe operation reported, in the order it was reported. */
final class RecordingToolListener implements UniverseToolListener {

    record RecordedToolStep(String label, String detail) {}

    private final List<RecordedToolStep> steps = new ArrayList<>();
    private final List<String> events = new ArrayList<>();
    private final Set<String> foundAccountIds = new LinkedHashSet<>();
    private final Map<String, CapturedCompanyDetails> researched = new LinkedHashMap<>();
    private final Map<String, String> operatedBrands = new LinkedHashMap<>();
    private int vendorSearches;

    @Override
    public synchronized int startStep(String label) {
        events.add("startStep");
        steps.add(new RecordedToolStep(label, null));
        return steps.size() - 1;
    }

    @Override
    public synchronized void finishStep(int index, String detail) {
        events.add("finishStep");
        steps.set(index, new RecordedToolStep(steps.get(index).label(), detail));
    }

    @Override
    public synchronized void found(Collection<String> apolloAccountIds) {
        events.add("found");
        foundAccountIds.addAll(apolloAccountIds);
    }

    @Override
    public synchronized void researched(String linkedinSlug, CapturedCompanyDetails details) {
        events.add("researched");
        researched.put(linkedinSlug, details);
    }

    @Override
    public synchronized void operates(String companyKey, String brand) {
        events.add("operates");
        operatedBrands.put(companyKey, brand);
    }

    @Override
    public synchronized void countVendorSearches(int searches) {
        events.add("countVendorSearches");
        vendorSearches += searches;
    }

    synchronized List<RecordedToolStep> steps() {
        return List.copyOf(steps);
    }

    synchronized List<String> events() {
        return List.copyOf(events);
    }

    synchronized List<String> foundAccountIds() {
        return List.copyOf(foundAccountIds);
    }

    synchronized Map<String, CapturedCompanyDetails> researched() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(researched));
    }

    synchronized Map<String, String> operatedBrands() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(operatedBrands));
    }

    synchronized int vendorSearches() {
        return vendorSearches;
    }
}
