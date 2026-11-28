# Service and Domain unit tests 

## Class skeleton

```java
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private UserMapper userMapper;

    @InjectMocks private UserService userService;
    //...
}
```

Mock every collaborator of the service. Use strict stubs (the Mockito extension
default): don't stub anything the test doesn't use.

## Naming

`methodName_condition_expectedResult`, e.g. `getById_userNotFound_throwsAppException`

## Rules

- Create entities via test mothers/builders in `test_utils` (`*Mother` / `*Builder`), never inline constructors. Refer to `references/fixtures.md`.
- Build response DTOs in private `given*` helpers using fixture constants and api.
- Declare ids as local variables at the top of the test (`Long userId = 1L;`).
- Stub with `when(repo.method(arg)).thenReturn(...)`.
- Assert the result with AssertJ, then `verify` only the interactions that matter.
- For state changes on an entity (deactivate), assert the entity state directly,
  with no `verify` needed.
- Don't test straightforward and obvious behavior


## Exception path

Always check the error code, not just the exception type. Then verify that
nothing downstream happened:

```java
assertThatThrownBy(() -> userService.getById(userId))
        .isInstanceOf(AppException.class)
        .matches(ex -> ((AppException) ex).getErrorCode() == UserErrorCode.NOT_FOUND);

verify(userMapper, never()).toResponse(any());
```

## State change

```java
@Test
void deactivateUser_ShouldChangeState() {
    Long userId = 1L;
    User user = UserFixtures.userWithId(userId);
    when(userRepository.findById(userId)).thenReturn(Optional.of(user));

    userService.deactivateUser(userId);

    assertThat(user.isActive()).isFalse();
}
```

## What to cover per service method

- Happy path (result and key interactions).
- Business rule violations (limits, duplicates, inactive state) with the correct
  error code and missing interactions
- Entity state after the call, when the method mutates it.
- Try to cover several branches