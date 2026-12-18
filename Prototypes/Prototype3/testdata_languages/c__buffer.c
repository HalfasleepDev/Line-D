#include <stdio.h>
#include <stdlib.h>

typedef struct {
    int size;
    char *data;
} buffer;

int main(void) {
    buffer *b = malloc(sizeof(buffer));
    printf("%d\n", b->size);
    free(b);
    return 0;
}
