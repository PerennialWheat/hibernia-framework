package io.paradaux.hibernia.framework.commander.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;

import java.util.List;

/**
 * NeoForge/Brigadier argument type for money inputs: parses any contiguous run
 * of non-whitespace characters as the raw token and leaves BigDecimal parsing to
 * {@code BigDecimalResolver}, preserving the framework's friendly invalid-amount
 * feedback. The client icon type is a word.
 */
public final class BigDecimalArgumentType implements ArgumentType<String> {

    private static final BigDecimalArgumentType INSTANCE = new BigDecimalArgumentType();
    private static final List<String> EXAMPLES = List.of("100", "100.50", "1,000.00");
    private static final SimpleCommandExceptionType EXPECTED =
            new SimpleCommandExceptionType(() -> "Expected an amount");

    private BigDecimalArgumentType() {}

    public static BigDecimalArgumentType bigDecimal() {
        return INSTANCE;
    }

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        while (reader.canRead() && !Character.isWhitespace(reader.peek())) {
            reader.skip();
        }
        if (reader.getCursor() == start) {
            throw EXPECTED.createWithContext(reader);
        }
        return reader.getString().substring(start, reader.getCursor());
    }

    @Override
    public List<String> getExamples() {
        return EXAMPLES;
    }
}
