package Final_Prep;

interface Camera {
    void takePicture();
}

interface Phone {
    void makeCall();
}

interface MusicPlayer {
    void playMusic();
}

class Device {
    String brand;

    Device(String brand) {
        this.brand = brand;
    }
}

class SmartPhone extends Device
implements Camera, Phone, MusicPlayer {

    SmartPhone(String brand) {
        super(brand);
    }

    @Override
    public void takePicture() {
        System.out.println("Taking picture...");
    }

    @Override
    public void makeCall() {
        System.out.println("Making phone call...");
    }

    @Override
    public void playMusic() {
        System.out.println("Playing music...");
    }
}



public class interfaces_2 {
    
      public static void main(String[] args) {

        SmartPhone phone = new SmartPhone("Samsung");

        phone.takePicture();
        phone.makeCall();
        phone.playMusic();
    }
}
