package io.paradaux.hibernia.framework.events;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import com.google.inject.name.Named;
import io.paradaux.hibernia.framework.platform.HiberniaMod;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Set;

/**
 * Registers DI-managed NeoForge event listeners: listener instances are bound
 * into a named Guice multibinder and registered on the game event bus in one
 * call from the mod bootstrap.
 */
@Singleton
public class ListenerManager {

    private final HiberniaMod mod;
    private final Set<Object> listeners;

    @Inject
    public ListenerManager(HiberniaMod mod, @Named("hibernia.listeners") Set<Object> listeners) {
        this.mod = mod;
        this.listeners = listeners;
    }

    /** Register every bound listener on the NeoForge game event bus. */
    public void registerAll() {
        for (Object listener : listeners) {
            NeoForge.EVENT_BUS.register(listener);
        }
    }
}
