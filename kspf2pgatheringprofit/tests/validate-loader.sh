#!/usr/bin/env bash
# Run with JDK 21, the v2.3.3 Source Loader jar and the 2.6.74 client jar.
set -euo pipefail
loader=${1:?Pass the Source Loader JAR as argument 1}
client=${2:?Pass the Microbot JAR as argument 2}
plugin=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/src"
mkdir "$work/src/kspf2pgatheringprofit" "$work/src/kspsupport"
cp "$plugin"/*.java "$work/src/kspf2pgatheringprofit/"
cp "$plugin/../kspsupport"/*.java "$work/src/kspsupport/"
cat > "$work/LoaderCheck.java" <<'JAVA'
import java.nio.file.Files;
import java.nio.file.Path;

public class LoaderCheck
{
    public static void main(String[] args) throws Exception
    {
        var loader = Class.forName("net.runelite.client.plugins.microbot.loader.KspSourceLoaderPlugin");
        var constants = loader.getDeclaredField("PLUGIN_CONSTANTS");
        constants.setAccessible(true);
        Path src = Path.of(args[0]);
        Files.writeString(src.resolve("PluginConstants.java"), (String) constants.get(null));
        var compile = loader.getDeclaredMethod("compile", Path.class, Path.class, String.class);
        compile.setAccessible(true);
        Path classes = src.resolveSibling("classes");
        compile.invoke(loader.getConstructor().newInstance(), src, classes, "kspf2pgatheringprofit");
        try (var files = Files.walk(classes))
        {
            var outputs = files.filter(path -> path.toString().endsWith(".class")).toArray(Path[]::new);
            if (outputs.length == 0) throw new AssertionError("No compiler output");
            for (Path output : outputs)
            {
                byte[] bytes = Files.readAllBytes(output);
                if (bytes[6] != 0 || bytes[7] != 55) throw new AssertionError("Unexpected target " + output);
            }
            System.out.println("Verified " + outputs.length + " Java 11 class files");
        }
    }
}
JAVA
java -Duser.home="$work" -cp "$loader:$client" "$work/LoaderCheck.java" "$work/src"
# Keep test code off the production classpath during the first loader invocation.
mkdir "$work/src/kspf2pgatheringprofit/tests"
cp "$plugin"/tests/*.java "$work/src/kspf2pgatheringprofit/tests/"
java -Duser.home="$work" -cp "$loader:$client" "$work/LoaderCheck.java" "$work/src"
package=net.runelite.client.plugins.microbot.kspf2pgatheringprofit
for test in "$plugin"/tests/*Test.java; do
    java -Duser.home="$work" -ea -cp "$work/classes:$client" "$package.$(basename "$test" .java)"
done
cat > "$work/Catalog.java" <<'JAVA'
package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.ArrayList;
import java.util.List;

public final class Catalog
{
    public static void main(String[] args)
    {
        System.out.println("# Production recipes\n");
        System.out.println("Generated from ProcessingProfitMethod. Levels show the skill requirement and the minimum level used by selection. The plugin waits for its no-burn threshold on fish and baked foods by default. Early cooking uses level-dependent projections. Rates are baseline estimates. Ingredients, tools and outputs use item IDs.\n");
        System.out.println("| Saved recipe | Skill | Level / selection | Station | Inputs | Tools | Output | XP per success | Attempts/h | Success |");
        System.out.println("|---|---|---|---|---|---|---|---|---|---|");
        for (ProcessingProfitMethod method : ProcessingProfitMethod.values())
        {
            ProductionRecipe recipe = method.recipe;
            List<String> inputs = new ArrayList<>();
            for (var item : recipe.ingredients()) inputs.add(item.quantity + " × " + item.itemId);
            if (recipe.feePerAttempt() > 0) inputs.add(recipe.feePerAttempt() + " GP fee");
            for (var item : recipe.consumables())
                inputs.add(item.quantity + " × " + item.itemId + " per " + item.attemptsPerUse + " attempts");
            System.out.printf("| %s | %s | %d / %d | %s | %s | %s | %s (%d) | %s | %d | %s%% |%n",
                    method.name(), recipe.skill(), recipe.level(), method.minimumSelectionLevel,
                    recipe.station(), String.join(", ", inputs), recipe.reusableTools().isEmpty() ? "—" : recipe.reusableTools(),
                    method.outputName, recipe.outputId(), recipe.xpPerSuccess(), recipe.attemptsPerHour(),
                    Math.round(100 * recipe.successProbability()));
        }
    }
}
JAVA
java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -cp "$work/classes:$client" -d "$work/classes" "$work/Catalog.java"
java -cp "$work/classes:$client" "$package.Catalog" > "$work/catalog.md"
if [[ ${3:-} == --update-catalog ]]; then
    cp "$work/catalog.md" "$plugin/RECIPES.md"
else
    diff -u "$plugin/RECIPES.md" "$work/catalog.md"
fi
