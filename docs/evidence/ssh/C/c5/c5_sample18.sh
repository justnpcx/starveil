#!/bin/bash
printf '\033[3J\033[2J\033[H'
for i in $(seq -f 'LINE%02g' 1 17); do echo "$i alpha beta gamma delta epsilon zeta eta"; done
echo '最后一行-中文测试'
