package app.lightmove.api.workspace.service;

import app.lightmove.api.common.language.constant.Language;
import app.lightmove.api.common.language.model.LanguagePreferences;
import app.lightmove.api.common.language.service.Languages;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.workspace.model.Workspace;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** The one place the order lives: the language a person chose, else their workspace's, else English. */
@Service
@RequiredArgsConstructor
public class LanguagePreferenceService {

    private final Languages languages;

    /** @param workspace null outside any workspace, where only the person's own choice and English remain */
    public LanguagePreferences forPerson(User user, Workspace workspace) {
        Language workspaceLanguage = forWorkspace(workspace);
        Language own = languages.shownOf(user.getLanguage()).orElse(null);
        return new LanguagePreferences(own != null ? own : workspaceLanguage, own, workspaceLanguage);
    }

    public Language forWorkspace(Workspace workspace) {
        return workspace == null ? Language.EN : languages.shownOf(workspace.getLanguage()).orElse(Language.EN);
    }
}
