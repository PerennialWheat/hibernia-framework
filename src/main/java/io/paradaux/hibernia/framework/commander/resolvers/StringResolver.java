package io.paradaux.hibernia.framework.commander.resolvers;

import io.paradaux.hibernia.framework.commander.spi.ParameterResolver;
import io.paradaux.hibernia.framework.utils.StringUtils;
import net.minecraft.commands.CommandSourceStack;

import java.util.Optional;

public class StringResolver implements ParameterResolver<String> {
    @Override
    public Class<String> type() {
        return String.class;
    }

    @Override
    public Optional<String> resolve(String token, CommandSourceStack sender) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String sanitized = StringUtils.sanitize(token);
        if (sanitized.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(sanitized);
    }
}
