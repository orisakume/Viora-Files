package com.viora.files;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.ZipFile;

public class ArchiveRoundTripTest {
    public static void main(String[] args) throws Exception {
        File temp = Files.createTempDirectory("pixel-archive-").toFile();
        try {
            File dir = new File(temp, "nested");
            Files.createDirectories(new File(dir, "empty").toPath());
            File text = new File(temp, "note.txt");
            File data = new File(dir, "sample.bin");
            byte[] bytes = new byte[270007];
            new Random(53).nextBytes(bytes);
            Files.write(data.toPath(), bytes);
            Files.write(text.toPath(), "test data".getBytes("UTF-8"));
            File archive = new File(temp, "sample.zip");
            FileOps.zip(Arrays.asList(text, dir), archive);
            try (ZipFile zip = new ZipFile(archive)) {
                if (zip.size()!=4) throw new AssertionError("ZIP directory entries");
            }
            File output = new File(temp, "output");
            FileOps.unzip(archive, output);
            if (!new File(output,"nested/empty").isDirectory()
                    || !Arrays.equals(bytes, Files.readAllBytes(new File(output,"nested/sample.bin").toPath()))
                    || !Arrays.equals(Files.readAllBytes(text.toPath()),Files.readAllBytes(new File(output,"note.txt").toPath())))
                throw new AssertionError("Round trip failed");
            System.out.println("PASS ZIP round trip: nested binary, text and empty folder");
        } finally { FileOps.delete(temp); }
    }
}
