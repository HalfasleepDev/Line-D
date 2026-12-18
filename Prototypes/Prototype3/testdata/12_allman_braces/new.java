public class Shape
{
    private double width;
    private double length;

    public double perimeter()
    {
        return 2 * (width + length);
    }

    public double area()
    {
        return width * length;
    }
}
