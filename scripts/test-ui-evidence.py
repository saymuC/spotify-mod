#!/usr/bin/env python3
"""Offline tests for fail-closed UI evidence checks."""
import importlib.util
import pathlib
import struct
import tempfile
import unittest
import zipfile
from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parent


def load(name):
    spec = importlib.util.spec_from_file_location(name, ROOT / (name + ".py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


comparison = load("compare-ui-catalogue")
archive = load("verify-ui-archive")


class EvidenceTest(unittest.TestCase):
    def test_catalogue_geometry_and_self_similarity(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = pathlib.Path(tmp) / "0000_spotify-sui-catalogue.png"
            image = Image.new("RGB", (854,480), (16,18,20))
            draw = ImageDraw.Draw(image)
            draw.rectangle((66,8,785,471),fill=comparison.PANEL)
            draw.rectangle((90,60,730,90),fill=comparison.ACCENT)
            image.save(path)
            normalized, box = comparison.normalize(comparison.locate(tmp))
            self.assertEqual((66,8,786,472),box)
            self.assertAlmostEqual(1,comparison.ssim(normalized,normalized))
            with self.assertRaises(ValueError):
                comparison.inventory(tmp)
            # An invalid panel geometry cannot be accepted simply because the images match.
            image = Image.new("RGB", (400,400), comparison.PANEL)
            image.save(path)
            with self.assertRaises(ValueError):
                comparison.normalize(path)

    def test_login_crop_at_different_native_extents(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = []
            for width,height in ((854,480),(1280,720)):
                image=Image.new("RGB",(width,height),(16,18,20))
                x=((width//2-360)//2)*2
                ImageDraw.Draw(image).rectangle((x+30,100,x+690,130),fill=comparison.ACCENT)
                path=pathlib.Path(tmp)/f"{width}.png"
                image.save(path)
                out.append(comparison.login_region(path,2))
            self.assertAlmostEqual(1,comparison.ssim(*out))

    def test_packaged_required_entries_and_bytecode(self):
        with tempfile.TemporaryDirectory() as tmp:
            path=pathlib.Path(tmp)/"fixture.jar"
            def write(major,omit=None):
                names=archive.REQUIRED+["ui/platform/ForgeUiHost","client/LegacyReportScreen","client/LegacyUpdatesScreen"]+[
                    "client/SharedLegacy"+n+"Screen" for n in ("Player","Settings","Hud","Element","Keys","Login")]
                with zipfile.ZipFile(path,"w") as z:
                    z.writestr("mcmod.info","[]")
                    for name in names:
                        if name != omit:
                            z.writestr(archive.PREFIX+name+".class",struct.pack(">IHH",0xCAFEBABE,0,major))
            write(52)
            archive.verify(tmp,"forge")
            write(65)
            with self.assertRaises(ValueError):
                archive.verify(tmp,"forge")
            write(52,"ui/screens/login/LoginScreen")
            with self.assertRaises(ValueError):
                archive.verify(tmp,"forge")


if __name__ == "__main__":
    unittest.main()
