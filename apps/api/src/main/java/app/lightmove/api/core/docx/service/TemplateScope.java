package app.lightmove.api.core.docx.service;

import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.model.TemplateValue;
import java.util.List;
import java.util.Optional;

/**
 * Where a tag's path is looked up: the item a section is on, then each scope around it out to the root, as mustache
 * does. {@code .} is the item itself; {@code a.b} finds {@code a} the same way, then reads {@code b} inside it.
 */
final class TemplateScope {

    private final TemplateValue current;
    private final TemplateScope outer;

    private TemplateScope(TemplateValue current, TemplateScope outer) {
        this.current = current;
        this.outer = outer;
    }

    static TemplateScope root(TemplateFields fields) {
        return new TemplateScope(fields, null);
    }

    TemplateScope enter(TemplateValue item) {
        return new TemplateScope(item, this);
    }

    Optional<TemplateValue> lookup(String path) {
        if (path.equals(".")) {
            return Optional.of(current);
        }
        List<String> names = List.of(path.split("\\."));
        Optional<TemplateValue> found = first(names.getFirst());
        for (String name : names.subList(1, names.size())) {
            found = found.flatMap(value -> value instanceof TemplateFields fields ? fields.field(name) : Optional.empty());
        }
        return found;
    }

    private Optional<TemplateValue> first(String name) {
        for (TemplateScope scope = this; scope != null; scope = scope.outer) {
            if (scope.current instanceof TemplateFields fields && fields.fields().containsKey(name)) {
                return fields.field(name);
            }
        }
        return Optional.empty();
    }
}
