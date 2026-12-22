package records

type Labels map[string]string

type User struct{ Name string }

func (u *User) Display() string { return u.Name }

type Render[T any] func(name string) (T, error)
