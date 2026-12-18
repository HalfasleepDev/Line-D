package demo

data class Point(val x: Int, val y: Int)

fun distance(a: Point, b: Point): Int {
    val dx = a.x - b.x
    return dx * dx
}

fun main() {
    println(distance(Point(0, 0), Point(3, 4)))
}
