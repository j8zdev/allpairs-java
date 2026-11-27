package allpairs.jexl;

import allpairs.Computed;
import allpairs.ConditionalValues;
import allpairs.Constraint;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.commons.jexl3.JexlBuilder;
import org.apache.commons.jexl3.JexlEngine;
import org.apache.commons.jexl3.JexlException;
import org.apache.commons.jexl3.JexlScript;
import org.apache.commons.jexl3.MapContext;
import org.apache.commons.jexl3.introspection.JexlPermissions;

/** Constraints, berechnete Parameter und bedingte Werte aus JEXL-Ausdrücken. */
public final class Expressions {
    public record When<T>(String condition, T then) {
        boolean isOtherwise() {
            return condition == null || condition.isBlank();
        }
    }

    public static final class ExpressionException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        ExpressionException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private final JexlEngine engine;

    public Expressions() {
        this(
                new JexlBuilder()
                        .strict(true)
                        .silent(false)
                        .safe(false)
                        .cache(1024)
                        .permissions(
                                JexlPermissions.RESTRICTED.compose(
                                        "java.time.*", "allpairs.jexl.*"))
                        .namespaces(Collections.singletonMap(null, new DateFunctions()))
                        .create());
    }

    public Expressions(JexlEngine engine) {
        this.engine = Objects.requireNonNull(engine, "engine");
    }

    public Constraint constraint(String expression) {
        Compiled compiled = compile(expression);
        if (compiled.variables.isEmpty()) {
            throw new ExpressionException(
                    "constraint '" + expression + "' does not refer to any parameter", null);
        }
        return Constraint.of(compiled.variables, compiled::isTrue);
    }

    public Computed computed(String name, String expression) {
        Compiled compiled = compile(expression);
        return Computed.of(name, compiled.variables, compiled::evaluate);
    }

    public Computed computed(String name, List<When<String>> cases) {
        checkOtherwiseIsLast(name, cases);
        Computed.Builder builder = Computed.builder(name);
        for (When<String> when : cases) {
            Compiled result = compile(when.then());
            if (when.isOtherwise()) {
                builder.otherwise(result.variables, result::evaluate);
            } else {
                Compiled condition = compile(when.condition());
                Set<String> variables = new LinkedHashSet<>(condition.variables);
                variables.addAll(result.variables);
                builder.when(variables, condition::isTrue, result::evaluate);
            }
        }
        return builder.build();
    }

    public ConditionalValues conditionalValues(String name, List<When<List<?>>> cases) {
        checkOtherwiseIsLast(name, cases);
        ConditionalValues.Builder builder = ConditionalValues.builder(name);
        for (When<List<?>> when : cases) {
            if (when.isOtherwise()) {
                builder.otherwise(when.then());
            } else {
                Compiled condition = compile(when.condition());
                builder.when(condition.variables, condition::isTrue, when.then());
            }
        }
        return builder.build();
    }

    private static void checkOtherwiseIsLast(String name, List<? extends When<?>> cases) {
        for (int i = 0; i < cases.size() - 1; i++) {
            if (cases.get(i).isOtherwise()) {
                throw new IllegalArgumentException(
                        "'" + name + "': a row without condition must be the last one");
            }
        }
    }

    private Compiled compile(String expression) {
        Objects.requireNonNull(expression, "expression");
        try {
            return new Compiled(expression, engine.createScript(encode(expression)));
        } catch (JexlException e) {
            throw new ExpressionException(
                    "invalid expression '" + expression + "': " + e.getMessage(), e);
        }
    }

    static String encode(String expression) {
        StringBuilder result = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < expression.length(); i++) {
            char c = expression.charAt(i);
            if (quote != 0) {
                result.append(c);
                if (c == '\\' && i + 1 < expression.length()) {
                    result.append(expression.charAt(++i));
                } else if (c == quote) {
                    quote = 0;
                }
            } else if (c == '\'' || c == '"') {
                quote = c;
                result.append(c);
            } else if (c > 127 && Character.isLetterOrDigit(c)) {
                result.append('$').append(String.format("%04x", (int) c));
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }

    static String decode(String name) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '$' && name.substring(i + 1).matches("[0-9a-f]{4}.*")) {
                result.append((char) Integer.parseInt(name.substring(i + 1, i + 5), 16));
                i += 4;
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }

    private static final class Compiled {
        final String source;
        final JexlScript script;
        final List<String> variables;

        Compiled(String source, JexlScript script) {
            this.source = source;
            this.script = script;
            Set<String> names = new LinkedHashSet<>();
            for (List<String> variable : script.getVariables()) {
                names.add(decode(variable.get(0)));
            }
            this.variables = List.copyOf(names);
        }

        Object evaluate(Map<String, Object> values) {
            try {
                Map<String, Object> context = new HashMap<>();
                for (Map.Entry<String, Object> entry : values.entrySet()) {
                    context.put(encode(entry.getKey()), entry.getValue());
                }
                return script.execute(new MapContext(context));
            } catch (JexlException e) {
                throw new ExpressionException(
                        "expression '" + source + "' failed for " + values + ": " + e.getMessage(),
                        e);
            }
        }

        boolean isTrue(Map<String, Object> values) {
            Object result = evaluate(values);
            if (!(result instanceof Boolean)) {
                throw new ExpressionException(
                        "expression '" + source + "' must be true or false but is " + result
                                + " for " + values,
                        null);
            }
            return (Boolean) result;
        }
    }
}
