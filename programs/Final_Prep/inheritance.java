package Final_Prep;



class person{

    private String name;
    private int age;

    person(String name, int age){

        this.name=name;
        this.age=age;

    }


    public void display(){
        System.out.println("Name: "+name+"\nAge: "+age);
    }

}


class teacher extends person{

    private String department;

    teacher(String name, int age, String department){
        super(name,age);
        this.department=department;
    }


    @Override
    public void display(){

        super.display();
        System.out.println("Department: "+department);
    }
}






public class inheritance {
    


    public static void main(String [] arg){
    teacher t1=new teacher("Sameed u rehmar", 30, "Computer Science");

    
    t1.display();

    }

}
