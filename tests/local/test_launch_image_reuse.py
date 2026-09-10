import json
import sys
from pathlib import Path
from types import SimpleNamespace

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'scripts'))
import local_stack


def test_daily_launch_builds_only_missing_images(monkeypatch):
    commands = []
    monkeypatch.setattr(local_stack, 'compose', lambda *args: commands.append(args))
    monkeypatch.setattr(local_stack, 'compose_output', lambda *args: json.dumps({
        'services': {name: {'image': f'minduel/{name}:local'} for name in local_stack.BUILDABLE_SERVICES}
    }))
    monkeypatch.setattr(local_stack.subprocess, 'run', lambda cmd, **kwargs:
                        SimpleNamespace(returncode=int(cmd[-1] == 'minduel/backend:local')))
    local_stack.preflight({'MINDUEL_NETWORK_PROFILE': 'lan'}, build_missing=True)
    assert [cmd for cmd in commands if cmd[1] == 'build'] == [('lan', 'build', 'backend')]


def test_daily_launch_does_not_build_when_all_images_exist(monkeypatch):
    commands = []
    monkeypatch.setattr(local_stack, 'compose', lambda *args: commands.append(args))
    monkeypatch.setattr(local_stack, 'compose_output', lambda *args: json.dumps({
        'services': {name: {'image': name} for name in local_stack.BUILDABLE_SERVICES}
    }))
    monkeypatch.setattr(local_stack.subprocess, 'run', lambda *args, **kwargs: SimpleNamespace(returncode=0))
    local_stack.preflight({'MINDUEL_NETWORK_PROFILE': 'lan'}, build_missing=True)
    assert not any(cmd[1] == 'build' for cmd in commands)
