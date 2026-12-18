package main

import "fmt"

func add(a int, b int) int {
    return a + b
}

func main() {
    total := add(1, 2)
    fmt.Println(total)
}
