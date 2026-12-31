import importlib.util
import json
import pathlib
import tempfile
import unittest
import zipfile

spec = importlib.util.spec_from_file_location("stage", pathlib.Path(__file__).with_name("prepare-distribution.py"))
stage = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stage)


class DistributionTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = pathlib.Path(self.temp.name)
        (self.root / "distribution").mkdir()
        (self.root / "gradle.properties").write_text("mod_version=0.1.0\n")
        self.manifest = {"publicationEnabled": False, "targets": [{
            "id": "forge-1.8.9", "loader": "forge", "minecraft": ["1.8.9"], "javaRuntime": 8,
            "artifact": "build/spotify-{version}.jar", "channel": "alpha"
        }]}
        (self.root / "distribution/targets.json").write_text(json.dumps(self.manifest))
        self.jar = self.root / "build/spotify-0.1.0.jar"
        self.jar.parent.mkdir()

    def make_jar(self, major=52, game="1.8.9"):
        with zipfile.ZipFile(self.jar, "w") as z:
            z.writestr("mcmod.info", json.dumps([{"modid": "spotify-mod", "version": "0.1.0", "mcversion": game}]))
            z.writestr("com/saymuc/spotifymod/client/ForgeSpotifyMod.class", b"\xca\xfe\xba\xbe\0\0" + major.to_bytes(2, "big"))
            z.writestr("xyz/gianlu/librespot/core/Session.class", b"\xca\xfe\xba\xbe\0\0\0\x34")

    def test_stage_preview_no_upload(self):
        self.make_jar()
        plan = stage.prepare(self.root, self.root / "stage", source_commit="a"*40)
        self.assertFalse(plan["publicationEnabled"])
        self.assertEqual(plan["sourceCommit"],"a"*40)
        self.assertEqual(plan["nextVersionCandidate"],"0.1.1")
        self.assertEqual(plan["version"],"0.1.0")
        self.assertEqual(len(plan["artifacts"][0]["sha256"]), 64)
        self.assertEqual(plan["artifacts"][0]["channel"], "alpha")

    def test_patch_candidate_and_provenance_validation(self):
        self.assertEqual(stage.next_patch("2.4.99"),"2.4.100")
        for bad in ("0.1", "0.01.1", "0.1.1-alpha", "1.2.999999999"):
            with self.assertRaises(ValueError):
                stage.next_patch(bad)
        self.make_jar()
        with self.assertRaises(ValueError):
            stage.prepare(self.root,self.root/"stage",source_commit="not-a-sha")
        self.assertFalse((self.root/"stage").exists())

    def test_fabric_metadata_and_isolated_dependency(self):
        target = {"loader": "fabric", "minecraft": ["1.21.11"], "id": "fabric-1.21.11", "javaRuntime": 21}
        with zipfile.ZipFile(self.jar, "w") as z:
            z.writestr("fabric.mod.json", json.dumps({"id": "spotify-mod", "version": "0.1.0",
                    "depends": {"minecraft": "~1.21.11"}}))
            z.writestr("META-INF/jars/librespot-player-test.jar", b"fixture")
            z.writestr("com/saymuc/spotifymod/SpotifyMod.class", b"\xca\xfe\xba\xbe\0\0\0\x41")
        stage.metadata_target(self.jar, target, "0.1.0")
        with self.assertRaises(ValueError):
            stage.metadata_target(self.jar, target, "0.2.0")

    def test_fabric_no_substring_or_missing_dependency(self):
        target = {"loader": "fabric", "minecraft": ["1.21.11"], "id": "fabric-1.21.11",
                  "javaRuntime": 21, "requiredDependencies": ["fabric-api"]}
        for game, deps in [("~1.21.111", {"fabric-api": "*"}), ("~1.21.11", {})]:
            with zipfile.ZipFile(self.jar, "w") as z:
                z.writestr("fabric.mod.json", json.dumps({"id": "spotify-mod", "version": "0.1.0",
                        "depends": {"minecraft": game, **deps}}))
                z.writestr("META-INF/jars/librespot-player-test.jar", b"fixture")
            with self.assertRaises(ValueError):
                stage.metadata_target(self.jar, target, "0.1.0")

    def test_reject_wrong_game(self):
        self.make_jar(game="1.21.11")
        with self.assertRaises(ValueError):
            stage.prepare(self.root, self.root / "stage")
        self.assertFalse((self.root / "stage").exists())

    def test_reject_java_17_in_java8_package(self):
        self.make_jar(61)
        with self.assertRaises(ValueError):
            stage.prepare(self.root, self.root / "stage")

    def test_reject_unknown_target(self):
        with self.assertRaises(ValueError):
            stage.prepare(self.root, self.root / "stage", ["missing"])


if __name__ == "__main__":
    unittest.main()
