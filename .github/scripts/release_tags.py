import argparse
import os
import re
import subprocess
from xml.etree import ElementTree


NUMBER = r"(?:0|[1-9][0-9]*)"
PRERELEASE = rf"(?:{NUMBER}|[0-9]*[A-Za-z-][0-9A-Za-z-]*)"
METADATA = r"[0-9A-Za-z-]+"
SEMVER = re.compile(
    rf"{NUMBER}\.{NUMBER}\.{NUMBER}"
    rf"(?:-{PRERELEASE}(?:\.{PRERELEASE})*)?"
    rf"(?:\+{METADATA}(?:\.{METADATA})*)?"
)


def verify_maven_version(tag):
    if not SEMVER.fullmatch(tag):
        raise SystemExit(f"Release tag {tag!r} is not a valid SemVer version.")

    pom = ElementTree.parse("build/publications/maven/pom-default.xml")
    version = pom.findtext("{http://maven.apache.org/POM/4.0.0}version")
    if version != tag:
        raise SystemExit(f"Maven version {version!r} does not match release tag {tag!r}.")


def print_previous_tag(tag):
    tags = subprocess.check_output(
        ["git", "tag", "--list", "--no-column"], encoding="ascii", errors="replace"
    )
    matches = [f"--match={name}" for name in tags.splitlines() if SEMVER.fullmatch(name)]
    if matches:
        parent = f"refs/tags/{tag}^"
        subprocess.run(
            ["git", "describe", "--tags", "--first-parent", "--abbrev=0", *matches, parent],
            stderr=subprocess.DEVNULL,
        )


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    commands = {"verify-maven-version": verify_maven_version, "previous-tag": print_previous_tag}
    parser.add_argument("command", choices=commands)
    args = parser.parse_args()
    commands[args.command](os.environ["RELEASE_TAG"])
