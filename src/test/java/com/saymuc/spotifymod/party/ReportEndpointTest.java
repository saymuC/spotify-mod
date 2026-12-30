package com.saymuc.spotifymod.party;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;

class ReportEndpointTest {
    @TempDir Path dir;
    @Test void reportIngress() throws Exception {ReportEndpointChecks.run(dir);}
}
