#ifndef LIST_H
#define LIST_H
#include <stdlib.h>

typedef struct node {
    int value;
    struct node *next;
} node;

node *list_push(node *head, int value);
#endif
