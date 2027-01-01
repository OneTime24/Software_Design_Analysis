// Design Pattern: Bridge (Structural)
// Slide Reference: Lecture 13-14 (Shape + Color)
interface Color {
    String applyColor();
}

class Red implements Color {
    @Override
    public String applyColor() { return "Red"; }
}

class Blue implements Color {
    @Override
    public String applyColor() { return "Blue"; }
}

abstract class Shape {
    protected Color color;

    public Shape(Color color) {
        this.color = color;
    }

    public abstract void draw();
}

class Circle extends Shape {
    public Circle(Color color) { super(color); }

    @Override
    public void draw() {
        System.out.println("Drawing a " + color.applyColor() + " Circle.");
    }
}

class Square extends Shape {
    public Square(Color color) { super(color); }

    @Override
    public void draw() {
        System.out.println("Drawing a " + color.applyColor() + " Square.");
    }
}

public class BridgeShapeColor {
    public static void main(String[] args) {
        Shape redCircle = new Circle(new Red());
        Shape blueSquare = new Square(new Blue());
        Shape blueCircle = new Circle(new Blue());

        redCircle.draw();
        blueSquare.draw();
        blueCircle.draw();
    }
}
