#!/bin/bash
printf '\033[3J\033[2J\033[H'
for i in $(seq -w 1 30); do
  if [ "$i" = "03" ] || [ "$i" = "15" ] || [ "$i" = "28" ]; then
    echo "ROW$i 中文选区测试-甲乙丙丁 END$i"
  else
    echo "ROW$i ascii-line-$i"
  fi
done
