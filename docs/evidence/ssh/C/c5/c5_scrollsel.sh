#!/bin/bash
printf '\033[3J\033[2J\033[H'
for i in $(seq -f 'ROW%03g' 1 80); do echo "$i ---- sample text for edge scroll selection test"; done
