"""Development mode switches only the admin service and persists across local starts."""
import subprocess

import pytest

import local_stack


def test_compose_remembers_admin_development(tmp_path, monkeypatch):
    marker = tmp_path / "admin-dev.enabled"
    monkeypatch.setattr(local_stack, "ADMIN_DEV_MARKER", marker)
    assert str(local_stack.ADMIN_DEV_COMPOSE) not in local_stack.compose_command("lan", "config")
    marker.touch()
    assert str(local_stack.ADMIN_DEV_COMPOSE) in local_stack.compose_command("lan", "config")
    assert str(local_stack.ADMIN_DEV_COMPOSE) not in local_stack.compose_command("lan", "config", admin_dev=False)


@pytest.mark.parametrize("disable", [False, True])
def test_switch_only_recreates_admin_and_reloads_proxy(tmp_path, monkeypatch, disable):
    marker = tmp_path / "admin-dev.enabled"
    marker.touch()
    monkeypatch.setattr(local_stack, "ADMIN_DEV_MARKER", marker)
    monkeypatch.setattr(local_stack, "environment", lambda: {"MINDUEL_NETWORK_PROFILE": "lan"})
    commands = []
    monkeypatch.setattr(local_stack.subprocess, "run", lambda command, **kwargs: commands.append(command))
    local_stack.admin_development(disable=disable)
    up = next(command for command in commands if "up" in command)
    assert "--no-deps" in up
    assert "--renew-anon-volumes" in up
    assert up[-1] == "admin-web"
    assert not any("down" in command for command in commands)
    assert commands[-1][-3:] == ["nginx", "-s", "reload"]
    assert marker.is_file() is (not disable)


def test_failed_build_does_not_enable_development(tmp_path, monkeypatch):
    marker = tmp_path / "admin-dev.enabled"
    monkeypatch.setattr(local_stack, "ADMIN_DEV_MARKER", marker)
    monkeypatch.setattr(local_stack, "environment", lambda: {"MINDUEL_NETWORK_PROFILE": "lan"})

    def fail(command, **kwargs):
        raise subprocess.CalledProcessError(1, command)

    monkeypatch.setattr(local_stack.subprocess, "run", fail)
    with pytest.raises(subprocess.CalledProcessError):
        local_stack.admin_development()
    assert not marker.exists()
