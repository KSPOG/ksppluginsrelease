package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.*;
import java.util.Properties;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

/** Local, account-scoped audit snapshot. Never authorizes a GE action. */
final class StandaloneFlipperJournal {
    private final Path file;
    StandaloneFlipperJournal(String account) {
        String key=UUID.nameUUIDFromBytes(account.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.UTF_8)).toString();
        file=Paths.get(System.getProperty("user.home"),".runelite","ksp","standalone-flipper",key+".properties");
    }
    Properties load() throws IOException {
        Properties p=new Properties();
        if(Files.notExists(file))return p;
        try(InputStream in=Files.newInputStream(file)){p.load(in);}
        return p;
    }
    void save(Properties p) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp=Files.createTempFile(file.getParent(),"journal-",".tmp");
        try {
            try(OutputStream out=Files.newOutputStream(tmp)){p.store(out,"Standalone Flipper observed transaction");}
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {Files.deleteIfExists(tmp);}
    }
}
