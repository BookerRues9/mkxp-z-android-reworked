# cmake -DIN=file -DOUT=file.xxd -DNAME=symbol -P xxd.cmake
# Same output as `xxd -i` (no xxd needed on the build machine).
file(READ "${IN}" HEX HEX)
string(LENGTH "${HEX}" N)
math(EXPR BYTES "${N} / 2")
string(REGEX REPLACE "([0-9a-f][0-9a-f])" "0x\\1," BODY "${HEX}")
file(WRITE "${OUT}" "unsigned char ${NAME}[] = {${BODY}};\nunsigned int ${NAME}_len = ${BYTES};\n")
