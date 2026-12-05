package com.sevtinge.hyperceiler.features.look;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Finds other modules that restyle the same apps as the look (LOOK section 11): a module Vector lists as enabled with a scope that holds a
 * process the look themes. Parses what the Vector command line prints; anything it cannot read gives no finding.
 */
public final class LookOtherModules {
    /** The processes the look themes. */
    public static final Set<String> THEMED = Set.of(LookSwitches.SETTINGS, LookSwitches.SYSTEMUI, LookSwitches.PLUGIN);

    private LookOtherModules() {
    }

    /**
     * @param enabledList output of {@code cli modules ls -e}: one module per line, the package name first
     * @param scopeOf     output of {@code cli scope ls <module>} for a package: one {@code package/user} per line, or null
     * @param own         this app's package, never reported
     * @return the packages of enabled modules whose scope holds a themed process
     */
    public static List<String> conflicts(String enabledList, Function<String, String> scopeOf, String own) {
        List<String> found = new ArrayList<>();
        if (enabledList == null) {
            return found;
        }
        for (String line : enabledList.split("\\R")) {
            String pkg = line.trim().split("\\s+")[0];
            if (!pkg.matches("[A-Za-z][\\w]*(\\.[A-Za-z][\\w]*)+") || pkg.equals(own) || found.contains(pkg)) {
                continue;
            }
            String scope = scopeOf.apply(pkg);
            if (scope == null) {
                continue;
            }
            for (String entry : scope.split("\\R")) {
                String app = entry.trim().split("/")[0];
                if (THEMED.contains(app)) {
                    found.add(pkg);
                    break;
                }
            }
        }
        return found;
    }
}
