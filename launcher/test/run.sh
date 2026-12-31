#!/bin/sh
# Проверка ядра на компьютере: sh test/run.sh ПАПКА_СБОРКИ
P=src/dev/marocto/cleanhome; mkdir -p "$1/pc"
javac -encoding UTF-8 -d "$1/pc" $P/Json.java $P/Fill.java $P/Spring.java $P/Cfg.java $P/Model.java "$1/gen/$P/S.java" test/ModelTest.java && java -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp "$1/pc" dev.marocto.cleanhome.ModelTest
