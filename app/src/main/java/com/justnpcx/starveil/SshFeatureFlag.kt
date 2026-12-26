package com.justnpcx.starveil

/**
 * SSH terminal feature flag (task book §工程总则).
 *
 * Default false: the Hub remote-tools group, the SSH nested graph and the
 * independent `starveil-ssh.db` are all invisible/absent while off. Segment H
 * flips this to true in the release PR.
 */
const val SSH_FEATURE_ENABLED: Boolean = false
