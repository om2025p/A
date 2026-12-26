import com.taha.installer.PackReader;

import java.io.File;
import java.util.List;

/** Runs the real PackReader against real archives on a plain JVM. */
public final class PackReaderTest {
    private static int failures;

    public static void main(String[] args) throws Exception {
        List<PackReader.Pack> addon = PackReader.read(new File(args[0]));
        check("mcaddon -> 2 packs", addon.size() == 2);
        check("mcaddon has 1 behavior pack", count(addon, PackReader.Kind.BEHAVIOR) == 1);
        check("mcaddon has 1 resource pack", count(addon, PackReader.Kind.RESOURCE) == 1);

        PackReader.Pack behavior = first(addon, PackReader.Kind.BEHAVIOR);
        check("behavior name", behavior.name.contains("Taha Wand"));
        check("behavior version", behavior.version.equals("1.0.0"));
        check("behavior uuid", behavior.uuid.length() == 36);
        check("behavior folder named after the pack", behavior.folder.equals("TahaWand[BP]"));
        check("behavior keeps manifest", behavior.files.containsKey("manifest.json"));
        check("behavior keeps scripts", behavior.files.containsKey("scripts/main.js"));
        check("behavior keeps item", behavior.files.containsKey("items/taha_wand.json"));

        PackReader.Pack resource = first(addon, PackReader.Kind.RESOURCE);
        check("resource folder named after the pack", resource.folder.equals("TahaWand[RP]"));
        check("resource keeps texture", resource.files.containsKey("textures/items/taha_wand.png"));

        List<PackReader.Pack> nested = PackReader.read(new File(args[1]));
        check("nested mcaddon -> 2 packs", nested.size() == 2);
        check("nested keeps both kinds",
                count(nested, PackReader.Kind.BEHAVIOR) == 1 && count(nested, PackReader.Kind.RESOURCE) == 1);

        List<PackReader.Pack> single = PackReader.read(new File(args[2]));
        check("standalone mcpack -> 1 pack", single.size() == 1);
        check("standalone mcpack root files", single.get(0).files.containsKey("manifest.json"));

        if (args.length > 3) {
            List<PackReader.Pack> thirdParty = PackReader.read(new File(args[3]));
            check("third-party addon parses", thirdParty.size() == 2);
            System.out.println("   third-party: " + thirdParty.get(0).describe());
        }

        System.out.println(failures == 0 ? "ALL PASS" : failures + " FAILURE(S)");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void check(String label, boolean ok) {
        if (!ok) {
            failures++;
        }
        System.out.println((ok ? "PASS  " : "FAIL  ") + label);
    }

    private static int count(List<PackReader.Pack> packs, PackReader.Kind kind) {
        int total = 0;
        for (PackReader.Pack pack : packs) {
            if (pack.kind == kind) {
                total++;
            }
        }
        return total;
    }

    private static PackReader.Pack first(List<PackReader.Pack> packs, PackReader.Kind kind) {
        for (PackReader.Pack pack : packs) {
            if (pack.kind == kind) {
                return pack;
            }
        }
        throw new IllegalStateException("no " + kind + " pack");
    }
}
