// Design Pattern: Builder (Creational)
// Slide Reference: Lecture 13-14 (HouseBuilder)
class House {
    private String walls;
    private String roof;
    private String doors;
    private boolean hasGarage;
    private boolean hasPool;

    public void setWalls(String walls) { this.walls = walls; }
    public void setRoof(String roof) { this.roof = roof; }
    public void setDoors(String doors) { this.doors = doors; }
    public void setGarage(boolean hasGarage) { this.hasGarage = hasGarage; }
    public void setPool(boolean hasPool) { this.hasPool = hasPool; }

    @Override
    public String toString() {
        return "House[walls=" + walls + ", roof=" + roof + ", doors=" + doors
                + ", garage=" + hasGarage + ", pool=" + hasPool + "]";
    }
}

class HouseBuilder {
    private House house = new House();

    public HouseBuilder buildWalls(String walls) {
        house.setWalls(walls);
        return this;
    }

    public HouseBuilder buildRoof(String roof) {
        house.setRoof(roof);
        return this;
    }

    public HouseBuilder buildDoors(String doors) {
        house.setDoors(doors);
        return this;
    }

    public HouseBuilder addGarage() {
        house.setGarage(true);
        return this;
    }

    public HouseBuilder addPool() {
        house.setPool(true);
        return this;
    }

    public House build() {
        return house;
    }
}

public class BuilderHouse {
    public static void main(String[] args) {
        House basic = new HouseBuilder()
                .buildWalls("Brick")
                .buildRoof("Concrete")
                .buildDoors("Wooden")
                .build();

        House luxury = new HouseBuilder()
                .buildWalls("Stone")
                .buildRoof("Tile")
                .buildDoors("Steel")
                .addGarage()
                .addPool()
                .build();

        System.out.println(basic);
        System.out.println(luxury);
    }
}
