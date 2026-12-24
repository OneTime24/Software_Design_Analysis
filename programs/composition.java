


class battery{

    public void supplypower(){
        System.out.println("Power supplied.....");
    }
}


class laptop{

    battery b1=new battery();

    public void turnon(){
        b1.supplypower();
    }

}

public class composition {
    public static void main(String[] args) {
        
        laptop l1=new laptop();

        l1.turnon();

    }
}
