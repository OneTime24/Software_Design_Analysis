

class animal{

    public void makesound(){
        System.out.println("Animal make sound .....");
    }
}



class dog extends animal{


    @Override 
    public void makesound(){
        System.out.println("Dog barks --- Bow bow....");
    }
}

public class overriden {
    
    public static void main(String[] args) {
        animal a1=new dog();
        a1.makesound();
    }
}
