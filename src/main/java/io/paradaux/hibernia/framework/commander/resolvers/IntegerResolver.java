package io.paradaux.hibernia.framework.commander.resolvers;

import io.paradaux.hibernia.framework.commander.spi.ParameterResolver;
import net.minecraft.commands.CommandSourceStack;

import java.util.Optional;

public class IntegerResolver implements ParameterResolver<Integer> {
    public Class<Integer> type() {
        return Integer.class;
    }

    public Optional<Integer> resolve(String token, CommandSourceStack sender) {
        try {
            return Optional.of(Integer.parseInt(token));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
