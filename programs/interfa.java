



interface flyable{


    void canfly();
}


interface swimable{

    void canswim();
}



 class duck implements flyable, swimable{

    @Override 
    public void canfly(){
        System.out.println("CAN FLY////");
    }

    public void canswim(){
        System.out.println("Can swim/////");
    }


}

public class interfa{

    public static void main(String[] args) {
        
        

        flyable f=new duck();

        swimable s=new duck();

        f.canfly();
        s.canswim();

    }
}