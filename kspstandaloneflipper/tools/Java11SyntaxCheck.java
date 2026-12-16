import com.sun.source.util.JavacTask;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/**
 * Parse all plugin and test sources with the Java 11 language level.
 * This intentionally does not resolve dependencies or replace the full
 * compile/regression suite in validate.py.
 */
public final class Java11SyntaxCheck {
    private Java11SyntaxCheck() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("Expected plugin directory");
        List<Path> sources = new ArrayList<>();
        try (var files = Files.walk(Path.of(args[0]))) {
            files.filter(path -> path.toString().endsWith(".java"))
                    .sorted(Comparator.naturalOrder())
                    .forEach(sources::add);
        }
        if (sources.isEmpty()) throw new IllegalStateException("No Java sources found");
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException("JDK compiler unavailable");
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager manager =
                     compiler.getStandardFileManager(diagnostics, null, null)) {
            var units = manager.getJavaFileObjectsFromPaths(sources);
            JavacTask parser = (JavacTask) compiler.getTask(
                    null, manager, diagnostics, List.of("--release", "11", "-proc:none"),
                    null, units);
            parser.parse();
        }
        int errors = 0;
        for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
            if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
                System.err.println(diagnostic);
                errors++;
            }
        }
        if (errors != 0) throw new IllegalStateException(errors + " Java syntax errors");
        System.out.println("Java 11 syntax passed for " + sources.size() + " source files");
    }
}
