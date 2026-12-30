"""Detect duplicate mapping keys in YAML files.

Spring Boot's OriginTrackedYamlLoader uses SnakeYAML's SafeConstructor, which
throws DuplicateKeyException on any duplicate key at the same mapping level.
A duplicate top-level key in application-<profile>.yaml therefore prevents the
application from booting at all on that profile.

Usage: python check_duplicate_yaml_keys.py <file> [<file> ...]
"""
import sys

import yaml


class DupDetector(yaml.SafeLoader):
    pass


def _no_duplicates(loader, node):
    mapping = {}
    for key_node, value_node in node.value:
        key = loader.construct_object(key_node, deep=True)
        if key in mapping:
            raise ValueError(
                f"duplicate key '{key}' at line {key_node.start_mark.line + 1}"
            )
        mapping[key] = loader.construct_object(value_node, deep=True)
    return mapping


DupDetector.add_constructor(
    yaml.resolver.BaseResolver.DEFAULT_MAPPING_TAG,
    lambda loader, node: _no_duplicates(loader, node),
)

status = 0
for path in sys.argv[1:]:
    try:
        with open(path, "r", encoding="utf-8-sig") as fh:
            yaml.load(fh, Loader=DupDetector)  # noqa: S506 - safe loader subclass
        print(f"OK       {path}")
    except ValueError as exc:
        print(f"DUPLICATE {path}: {exc}")
        status = 1
    except yaml.YAMLError as exc:
        print(f"YAMLERR  {path}: {str(exc).splitlines()[0]}")
        status = 1
sys.exit(status)
