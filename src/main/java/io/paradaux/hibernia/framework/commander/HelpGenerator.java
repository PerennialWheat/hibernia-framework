package io.paradaux.hibernia.framework.commander;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.paradaux.hibernia.framework.platform.PermissionChecker;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.minecraft.commands.CommandSourceStack;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Builds paginated, permission-filtered help from the routes the
 * {@link CommandManager} actually registered.
 */
@Singleton
public class HelpGenerator {

    public static final int DEFAULT_PAGE_SIZE = 8;
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private final CommandManager commandManager;
    private final PermissionChecker permissions;

    @Inject
    public HelpGenerator(CommandManager commandManager, PermissionChecker permissions) {
        this.commandManager = Objects.requireNonNull(commandManager, "commandManager");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
    }

    public Component render(CommandSourceStack sender, String root, int page) {
        return render(commandManager.routeIndex(), sender, root, page, DEFAULT_PAGE_SIZE, permissions);
    }

    public Component render(CommandSourceStack sender, String root, int page, int pageSize) {
        return render(commandManager.routeIndex(), sender, root, page, pageSize, permissions);
    }

    public List<RouteInfo> visibleRoutes(CommandSourceStack sender, String root) {
        return visible(commandManager.routeIndex(), sender, root, permissions);
    }

    public int pageCount(CommandSourceStack sender, String root, int pageSize) {
        return pageCount(visible(commandManager.routeIndex(), sender, root, permissions).size(), pageSize);
    }

    public static List<RouteInfo> visible(List<RouteInfo> routes, CommandSourceStack sender, String root,
                                          PermissionChecker permissions) {
        String wanted = root.toLowerCase(Locale.ROOT);
        return routes.stream()
                .filter(r -> !r.alias() && r.visibility().test(sender))
                .filter(r -> r.root().toLowerCase(Locale.ROOT).equals(wanted))
                .filter(r -> r.permission() == null || permissions.has(sender, r.permission()))
                .sorted(Comparator.comparing(RouteInfo::pattern))
                .toList();
    }

    public static int pageCount(int visibleCount, int pageSize) {
        if (pageSize < 1) throw new IllegalArgumentException("pageSize must be >= 1");
        if (visibleCount <= 0) return 1;
        return (visibleCount + pageSize - 1) / pageSize;
    }

    public static Component render(List<RouteInfo> routes, CommandSourceStack sender, String root,
                                   int page, int pageSize, PermissionChecker permissions) {
        List<RouteInfo> shown = visible(routes, sender, root, permissions);
        int pages = pageCount(shown.size(), pageSize);
        int clamped = Math.max(1, Math.min(page, pages));

        Component out = MINI.deserialize("<gold><bold>/" + MINI.escapeTags(root) + "</bold></gold> "
                + "<gray>help (page " + clamped + "/" + pages + ")</gray>");

        if (shown.isEmpty()) {
            return out.appendNewline().append(MINI.deserialize("<gray>No commands available.</gray>"));
        }

        int from = (clamped - 1) * pageSize;
        int to = Math.min(from + pageSize, shown.size());
        for (RouteInfo r : shown.subList(from, to)) {
            out = out.appendNewline().append(renderLine(root, r));
        }
        return out;
    }

    private static Component renderLine(String root, RouteInfo r) {
        String label = r.pattern().isEmpty()
                ? "/" + root
                : "/" + root + " " + r.pattern();
        StringBuilder line = new StringBuilder("<yellow>").append(MINI.escapeTags(label)).append("</yellow>");
        if (!r.description().isEmpty()) {
            line.append("<gray> — ").append(MINI.escapeTags(r.description())).append("</gray>");
        }
        return MINI.deserialize(line.toString());
    }
}
